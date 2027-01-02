package com.mangavault.metadata;

import static com.mangavault.importer.Parser.*;
import static com.mangavault.metadata.MetadataProvider.Comic;

import java.util.*;
import com.mangavault.common.TitleSearch;
import lombok.RequiredArgsConstructor;
import org.apache.commons.text.similarity.JaroWinklerSimilarity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class Catalogue {
  final JdbcTemplate db;
  final com.mangavault.common.WorkWindow window;
  final MetadataProvider provider;
  final ReleaseClient releases;
  final SourceOptions sources;

  public Comic refresh(long id) {
    var keys=EditionSources.keys(db,id);
    if(keys.isEmpty())throw new IllegalStateException("No verified external identifiers");
    var old=db.queryForMap("select * from catalogue where id=?",id);
    RuntimeException unavailable=new IllegalStateException("Check the source edition");
    for(String providerKey:List.of("mb","kitsu","mu")){
      String key=keys.get(providerKey);
      if(key==null)continue;
      try{
        Comic fresh=switch(providerKey){
          case "mb" -> provider.get(Long.parseLong(key));
          case "kitsu" -> {
            if(!sources.settings().kitsu())throw new IllegalStateException();
            yield sources.kitsu.get(Kitsu.BASE+Long.parseLong(key));
          }
          default -> releases.refresh(-Long.parseLong(key,36));
        };
        if(old.get("format")!=null&&!fresh.format().equals(old.get("format")))continue;
        if(providerKey.equals("mu")&&!key.equals(fresh.muId()))continue;
        if(providerKey.equals("mb")&&!key.equals(String.valueOf(fresh.id())))continue;
        if(fresh.id()==id)return fresh;
        // Secondary data can fill missing details, never replace the preferred edition.
        return new Comic(id,(String)old.get("title"),"",fresh.format(),
            blank(old,"genres")?fresh.genres():"",blank(old,"tags")?fresh.tags():"",
            "","",blank(old,"summary")?fresh.summary():"",blank(old,"cover")?fresh.cover():"",
            "",old.get("published")==null?fresh.year():null,null,null,null,(String)old.get("mu_id"));
      }catch(RuntimeException failure){unavailable=failure;}
    }
    throw unavailable;
  }

  static boolean blank(Map<String,Object> row,String key){
    return Objects.toString(row.get(key),"").isBlank();
  }

  // When both sources identify the same edition, retain one catalogue row.
  public long canonical(long id) {
    if (id >= 0) return id;
    var matches =
        db.queryForList(
            """
            select c.id from catalogue c left join catalogue earlier on earlier.id=?
            where c.mu_id=? and c.id>0 and (earlier.id is null or c.format=earlier.format)
            order by c.id limit 2
            """, Long.class,id,Long.toString(-id,36));
    return matches.size()==1 ? matches.getFirst() : id;
  }

  private void consolidate(Comic c) {
    if (c.id() <= 0 || c.muId() == null) return;
    long old;
    try{old=-Long.parseLong(c.muId(),36);}catch(NumberFormatException invalid){return;}
    if (old>=0 || old < -9007199254740991L)return;
    if (db.queryForList(
            "select id from catalogue where id=? and format=? for update",
            Long.class,
            old,
            c.format())
        .isEmpty()) return;
    if(canonical(old)!=c.id() || !db.queryForList("""
        select 1 from entries e join entries other on other.owner=e.owner
        where e.manga=? and other.manga=? limit 1
        """,old,c.id()).isEmpty())return;
    db.update(
        """
        update entries e left join entries other on other.owner=e.owner and other.manga=?
        set e.manga=?,e.revision=e.revision+1 where e.manga=? and other.id is null
        """,
        c.id(),
        c.id(),
        old);
    db.update(
        """
        insert into reader_marks(owner,manga,bookmark,favorite)
        select src.owner,?,src.bookmark,src.favorite from reader_marks src where src.manga=?
        on duplicate key update bookmark=greatest(reader_marks.bookmark,src.bookmark),favorite=greatest(reader_marks.favorite,src.favorite)
        """,
        c.id(),
        old);
    for (long id :
        db.queryForList("select id from entries where manga=? order by id", Long.class, c.id())) {
      com.mangavault.library.Library.adoptFavorite(db, id);
    }
    db.update(
        "insert ignore into feedback(owner,manga,reaction) select owner,?,reaction from feedback"
            + " where manga=?",
        c.id(),
        old);
    db.update(
        "insert ignore into discovery_bans(manga,created) select ?,created from discovery_bans"
            + " where manga=?",
        c.id(),
        old);
    db.update("delete from discovery_bans where manga=?", old);
    db.update("update comments set topic=? where topic=?", "series:" + c.id(), "series:" + old);
    db.update("update prior_matches set manga=? where manga=?", c.id(), old);
    db.update("delete from feedback where manga=?", old);
    db.update("update updates_feed set manga=? where manga=?", c.id(), old);
    db.update(
        "insert ignore into discover_pool(manga) select ? from discover_pool where manga=?",
        c.id(),
        old);
    db.update("""
        insert into edition_redirects(old_uid,manga) select edition_uid,? from catalogue
        where id=? and edition_uid is not null and not exists(select 1 from entries where manga=?)
        """,c.id(),old,old);
    db.update(
        "delete from catalogue where id=? and not exists(select 1 from entries where manga=?)",
        old,
        old);
  }

  @Value("${vault.refresh-days}")
  int days;

  final org.springframework.transaction.support.TransactionTemplate tx;

  // Coalesce repeat writes across neighbouring provider pages on a remote MySQL connection.
  private final com.github.benmanes.caffeine.cache.Cache<Comic,Long> stored =
      com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumSize(500)
          .expireAfterWrite(java.time.Duration.ofMinutes(20)).build();
  // Commit in small groups to avoid a separate network round-trip per transaction per title.
  // Publish cache entries only once their group has committed.
  // Preserve richer metadata already stored for a title when adding a chart result.
  synchronized List<Long> chartIds(List<Comic> entries){
    if(entries.isEmpty())return List.of();
    var known=new HashSet<>(db.queryForList("select id from catalogue where id in ("+
        Discovery.slots(entries.size())+")",Long.class,entries.stream().map(Comic::id).toArray()));
    storeBatch(entries.stream().filter(c->!known.contains(c.id())).toList());
    return entries.stream().map(c->canonical(c.id())).toList();
  }

  synchronized List<Long> storeBatch(List<Comic> comics){
    if(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive())
      return comics.stream().map(this::storeForDiscovery).toList();
    var result=new ArrayList<Long>();
    for(int i=0;i<comics.size();i+=8){
      var group=comics.subList(i,Math.min(i+8,comics.size()));
      var pending=new HashMap<Comic,Long>();
      tx.executeWithoutResult(status->{
        for(var comic:group){
          Long id=comic.id()>0?stored.getIfPresent(comic):null;
          if(id==null){
            id=storeForDiscovery(comic);
            if(comic.id()>0)pending.put(comic,id);
          }
          result.add(id);
        }
      });
      stored.putAll(pending);
    }
    return result;
  }

  static class EditionConflict extends IllegalArgumentException{
    EditionConflict(){super("The source edition changed. Compare the other results.");}
  }

  List<Long> safeBatch(List<Comic> entries){
    try{return storeBatch(entries);}
    catch(EditionConflict conflict){
      var ids=new ArrayList<Long>();
      for(var c:entries)try{ids.addAll(storeBatch(List.of(c)));}
      catch(EditionConflict skipped){ids.add(null);}
      return ids;
    }
  }

  public synchronized long storeForDiscovery(Comic c) {
    long id = canonical(c.id());
    if(id!=c.id()&&!c.format().equals(db.queryForObject("select format from catalogue where id=?",String.class,id)))
      throw new EditionConflict();
    if (id == c.id()) save(c);
    db.update(
        "insert into discover_pool(manga) values(?) on duplicate key update fetched=now()", id);
    return id;
  }

  public synchronized void save(Comic c) {
    if (c.id() < 0 && canonical(c.id()) != c.id()) return;
    tx.executeWithoutResult(
        status -> {
          var prior=db.queryForList("select format,mu_id from catalogue where id=? for update",c.id());
          if(!prior.isEmpty()){
            var old=prior.getFirst();
            if(!blank(old,"format")&&!old.get("format").equals(c.format())
                ||!blank(old,"mu_id")&&c.muId()!=null&&!old.get("mu_id").equals(c.muId()))
              throw new EditionConflict();
          }
          if (c.total() != null)
            db.update(
                "insert into updates_feed(manga,before_total,after_total) select id,total,? from"
                    + " catalogue where id=? and total<?",
                c.total(),
                c.id(),
                c.total());
          if(c.publication()!=null)publicationChanged(c);
          write(c,true);
          consolidate(c);
        });
  }

  static int status(String raw){
    return switch(Objects.toString(raw,"").toLowerCase(Locale.ROOT)){
      case "releasing","ongoing","current" -> 1;
      case "hiatus","on_hiatus" -> 2;
      case "cancelled","canceled" -> 4;
      case "completed","finished" -> 8;
      case "upcoming","unreleased" -> 16;
      default -> 0;
    };
  }
  void publicationChanged(Comic c){
    int bit=status(c.publication());
    if(bit==0)return;
    var rows=db.queryForList("select publication from catalogue where id=? for update",String.class,c.id());
    if(rows.isEmpty()||status(rows.getFirst())==0||status(rows.getFirst())==bit)return;
    String change=switch(bit){
      case 1 -> " is now ongoing.";
      case 2 -> " is on hiatus. I’ll keep your place.";
      case 4 -> " has been cancelled.";
      case 8 -> " has finished publishing.";
      default -> " is now listed as upcoming.";
    };
    db.update("""
        insert into notifications(owner,topic,message,target,mail_ok,chat_ok,reading_event,web_visible)
        select e.owner,?,concat(?,left(e.title,230),?),e.id,(a.mail_topics & ?)<>0,(a.chat_topics & ?)<>0,?=8,?<>8
        from entries e join accounts a on e.owner=a.id where e.manga=? and e.publication_override is null
          and e.status<>'Dropped' and not a.banned and ((a.mail_topics | a.chat_topics) & ?)<>0
        """,bit,bit==4?"Sad news — ":"",change,bit,bit,bit,bit,c.id(),bit);
  }

  void insertNew(Comic c) { write(c,false); }

  private void write(Comic c, boolean update) {
    db.update(
        """
        insert into catalogue(id,title,aliases,format,genres,tags,authors,artists,summary,cover,url,published,publication,community,total,mu_id,edition_uid)
        values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
        """ + (update ? """
        as n on duplicate key update title=if(catalogue.reviewed_fields & 1,catalogue.title,n.title),aliases=if(catalogue.reviewed_fields & 2,catalogue.aliases,coalesce(nullif(n.aliases,''),catalogue.aliases)),format=n.format,
        genres=if(catalogue.reviewed_fields & 4,catalogue.genres,coalesce(nullif(n.genres,''),catalogue.genres)),tags=if(catalogue.reviewed_fields & 8,catalogue.tags,coalesce(nullif(n.tags,''),catalogue.tags)),authors=coalesce(nullif(n.authors,''),catalogue.authors),artists=coalesce(nullif(n.artists,''),catalogue.artists),summary=if(catalogue.reviewed_fields & 16,catalogue.summary,coalesce(nullif(n.summary,''),catalogue.summary)),cover=if(catalogue.reviewed_fields & 32,catalogue.cover,coalesce(nullif(n.cover,''),catalogue.cover)),url=coalesce(nullif(n.url,''),catalogue.url),published=coalesce(n.published,catalogue.published),
        publication=coalesce(nullif(n.publication,''),catalogue.publication),community=coalesce(n.community,catalogue.community),total=coalesce(n.total,catalogue.total),mu_id=coalesce(n.mu_id,catalogue.mu_id),last_failure=null,refreshed=now(6)
        """ : ""),
        c.id(),
        c.title(),
        c.aliases(),
        c.format(),
        c.genres(),
        c.tags(),
        c.authors(),
        c.artists(),
        c.summary(),
        c.cover(),
        c.url(),
        c.year(),
        c.publication(),
        c.community(),
        c.total(),
        c.muId(), UUID.randomUUID().toString());
    EditionSources.record(db,c.id());
  }

  public static int confidence(String query, Comic c) {
    if (key(query).equals(key(c.title()))) return 100;
    if (Arrays.stream(c.aliases().split(", ")).anyMatch(a -> key(a).equals(key(query)))) return 96;
    String initials =
        Arrays.stream(c.title().split(" +"))
            .map(s -> s.substring(0, Math.min(1, s.length())))
            .reduce("", String::concat);
    if (query.length() > 1 && key(initials).equals(key(query))) return 85;
    return Math.min(
        94,
        (int) Math.round(new JaroWinklerSimilarity().apply(fuzzy(query), fuzzy(c.title())) * 100));
  }

  public Map<String, Object> search(String q) {
    if (q.length() > 500) throw new IllegalArgumentException("Query too long");
    if (q.startsWith("https://")) {
      String key = ReleaseClient.identify(q);
      if (key == null || !key.startsWith("mb:"))
        throw new IllegalArgumentException("Use a MangaBaka series link or a title.");
      long id = Long.parseLong(key.substring(3));
      if (provider.enabled())
        try {
          Comic item = provider.get(id);
          save(item);
          return Map.of("online", true, "hits", List.of(Map.of("comic", item, "confidence", 100,"provider","MangaBaka")));
        } catch (RuntimeException unavailable) {
          // A saved edition can still be chosen when the provider is offline.
        }
      return Map.of(
          "online",
          false,
          "hits",
          db.queryForList("select * from catalogue where id=?", id).stream()
              .map(c -> Map.of("comic", c, "confidence", 100,"provider",EditionSources.labels(db,List.of(id)).getOrDefault(id,"Source unknown")))
              .toList());
    }
    if (provider.enabled())
      try {
        List<Comic> primary=List.of();
        try{
          primary=provider.search(q);
          String fallback=TitleSearch.fallback(q);
          if(primary.isEmpty()&&!q.isBlank()&&!q.equals(fallback))primary=provider.search(fallback);
        }catch(RuntimeException unavailable){ /* Try other sources independently. */ }
        var origins=new HashMap<Long,String>();
        var labels=new HashMap<Long,String>();
        var hits = sources.supplement(q,primary,origins);
        if(hits.isEmpty())return cachedSearch(q);
        var ids=safeBatch(hits);
        var unique=new LinkedHashMap<Long,Comic>();
        for(int i=0;i<ids.size();i++){
          var c=hits.get(i);
          if(ids.get(i)==null)continue;
          long id=ids.get(i);
          labels.putIfAbsent(id,origins.getOrDefault(c.id(),"Source unknown"));
          unique.putIfAbsent(id,id==c.id()?c:new Comic(id,c.title(),c.aliases(),c.format(),c.genres(),
              c.tags(),c.authors(),c.artists(),c.summary(),c.cover(),c.url(),c.year(),c.publication(),c.community(),c.total(),c.muId()));
        }
        if(unique.isEmpty())return cachedSearch(q);
        hits=new ArrayList<>(unique.values());
        var ranked =
            hits.stream()
                .map(c -> Map.of("comic", c,"provider",labels.get(c.id()), "confidence", q.isBlank() ? 0 : confidence(q, c)))
                .sorted(Comparator.comparingInt(m -> -(int) m.get("confidence")))
                .toList();
        return Map.of("online", true, "hits", ranked);
      } catch (RuntimeException ignored) {
      }
    return cachedSearch(q);
  }

  List<Comic> savedCandidates(String q){
    if(q.isBlank())return List.of();
    return db.query("""
        select id,title,aliases,format,authors,url,published,total,mu_id from catalogue
        where format is not null and (title=? or locate(?,aliases)>0 or locate(?,title)>0)
        order by (title=?) desc,refreshed desc,id limit 20
        """,(rs,n)->new Comic(rs.getLong("id"),rs.getString("title"),rs.getString("aliases"),
          rs.getString("format"),"","",rs.getString("authors"),"","","",rs.getString("url"),
          rs.getObject("published",Integer.class),null,null,rs.getObject("total",Integer.class),
          rs.getString("mu_id")),q,q,q,q);
  }

  private Map<String,Object> cachedSearch(String query) {
    var rows=db.queryForList("""
        select id,title,aliases,genres,tags from catalogue
        order by (title=?) desc,(locate(?,aliases)>0 or locate(?,title)>0) desc,refreshed desc,id limit 1500
        """,query,query,query);
    if(!query.isBlank()) TitleSearch.narrow(rows,query);
    var ids=rows.stream().limit(40).map(x->x.get("id")).toList();
    if(ids.isEmpty()) return Map.of("online",false,"hits",List.of());
    var matches=db.queryForList("select * from catalogue where id in ("+
        String.join(",", Collections.nCopies(ids.size(),"?"))+")",ids.toArray());
    matches.sort(Comparator.comparingInt(row->ids.indexOf(row.get("id"))));
    var labels=EditionSources.labels(db,ids);
    return Map.of("online",false,"hits",matches.stream()
        .map(c -> Map.of("comic", c,"provider",labels.getOrDefault(((Number)c.get("id")).longValue(),"Source unknown"), "confidence", 0)).toList());
  }

  public void queue(long owner, long id) {
    db.update(
        "update entries set sync_state='queued',attempts=0,next_check=now(6) where owner=? and"
            + " id=?",
        owner,
        id);
  }

  @Scheduled(fixedDelayString = "${vault.interval}")
  void sync() {
    if (window.idle()) return;
    if (!provider.enabled()) return;
    var rows =
        db.queryForList(
            "select id,title,manga,attempts,edition from entries where sync_state in"
                + " ('queued','retry') and next_check<=now() order by next_check limit 1");
    if (rows.isEmpty()) {
      var stale =
          db.queryForList(
              "select id from catalogue where refreshed<date_sub(now(),interval ? day) and (last_failure is null or last_failure<date_sub(now(),interval 6 hour)) order by"
                  + " refreshed limit 1",
              Long.class,
              Math.max(1, days));
      if (!stale.isEmpty())
        try {
          save(refresh(stale.getFirst()));
        } catch (RuntimeException ignored) {
          db.update("update catalogue set last_failure=now() where id=?", stale.getFirst());
        }
      return;
    }
    var row = rows.getFirst();
    long id = (long) row.get("id");
    String title = (String) row.get("title");
    try {
      if (row.get("manga") != null) {
        save(refresh((long) row.get("manga")));
        finish(id, title, (long) row.get("manga"));
        return;
      }
      boolean novel = key(title).endsWith(" novel");
      String searchTitle = novel ? title.substring(0, title.length() - 6).strip() : title;
      var hits = provider.search(searchTitle);
      hits.forEach(this::save);
      var exact =
          hits.stream()
              .filter(
                  c ->
                      row.get("edition") != null
                          ? row.get("edition").equals(c.format())
                          : novel == "novel".equals(c.format()))
              .filter(c -> confidence(searchTitle, c) >= 96)
              .toList();
      if (exact.size() == 1
          && hits.size() < 20
          && key(exact.getFirst().title()).equals(key(searchTitle)))
        finish(id, title, exact.getFirst().id());
      else review(id);
    } catch (org.springframework.dao.DuplicateKeyException e) {
      review(id);
    } catch (RuntimeException e) {
      int attempts = ((Number) row.get("attempts")).intValue() + 1;
      db.update(
          "update entries set sync_state=?,attempts=?,next_check=timestampadd(second,?,now()) where"
              + " id=? and sync_state in ('queued','retry')",
          attempts >= 4 ? "review" : "retry",
          attempts,
          30 * (1 << Math.min(6, attempts)),
          id);
    }
  }

  void review(long id) {
    db.update(
        "update entries set sync_state='review' where id=? and sync_state in ('queued','retry')",
        id);
  }

  void finish(long id, String title, long manga) {
    db.update(
        "update entries set manga=?,sync_state='matched',attempts=0 where id=? and title=? and"
            + " sync_state in ('queued','retry')",
        manga,
        id,
        title);
    com.mangavault.library.Library.adoptFavorite(db, id);
  }
}
