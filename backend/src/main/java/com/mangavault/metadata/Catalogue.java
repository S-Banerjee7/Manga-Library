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

  Comic refresh(long id) {
    return id < 0 ? releases.refresh(id) : provider.get(id);
  }

  // When both sources identify the same edition, retain one catalogue row.
  public long canonical(long id) {
    if (id >= 0) return id;
    var matches =
        db.queryForList(
            "select id from catalogue where mu_id=? and id>0 order by id limit 1",
            Long.class,
            Long.toString(-id, 36));
    return matches.isEmpty() ? id : matches.getFirst();
  }

  private void consolidate(Comic c) {
    if (c.id() <= 0 || c.muId() == null) return;
    long old = -Long.parseLong(c.muId(), 36);
    if (db.queryForList(
            "select id from catalogue where id=? and format=? for update",
            Long.class,
            old,
            c.format())
        .isEmpty()) return;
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

  public synchronized long storeForDiscovery(Comic c) {
    long id = canonical(c.id());
    if (id == c.id()) save(c);
    db.update(
        "insert into discover_pool(manga) values(?) on duplicate key update fetched=now()", id);
    return id;
  }

  public synchronized void save(Comic c) {
    if (c.id() < 0 && canonical(c.id()) != c.id()) return;
    tx.executeWithoutResult(
        status -> {
          if (c.total() != null)
            db.update(
                "insert into updates_feed(manga,before_total,after_total) select id,total,? from"
                    + " catalogue where id=? and total<?",
                c.total(),
                c.id(),
                c.total());
          write(c,true);
          consolidate(c);
        });
  }

  void insertNew(Comic c) { write(c,false); }

  private void write(Comic c, boolean update) {
    db.update(
        """
        insert into catalogue(id,title,aliases,format,genres,tags,authors,artists,summary,cover,url,published,publication,community,total,mu_id)
        values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
        """ + (update ? """
        as n on duplicate key update title=n.title,aliases=n.aliases,format=n.format,
        genres=n.genres,tags=n.tags,authors=n.authors,artists=n.artists,summary=n.summary,cover=n.cover,url=n.url,published=n.published,
        publication=n.publication,community=n.community,total=coalesce(n.total,catalogue.total),mu_id=coalesce(n.mu_id,catalogue.mu_id),refreshed=now(6)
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
        c.muId());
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
          return Map.of("online", true, "hits", List.of(Map.of("comic", item, "confidence", 100)));
        } catch (RuntimeException unavailable) {
          // A saved edition can still be chosen when the provider is offline.
        }
      return Map.of(
          "online",
          false,
          "hits",
          db.queryForList("select * from catalogue where id=?", id).stream()
              .map(c -> Map.of("comic", c, "confidence", 100))
              .toList());
    }
    if (provider.enabled())
      try {
        var hits = provider.search(q);
        if(!q.isBlank()) {
          String fallback=TitleSearch.fallback(q);
          if(hits.isEmpty() && !q.equals(fallback)) hits=provider.search(fallback);
          var exact=hits.stream().filter(c->TitleSearch.score(q,c.title(),c.aliases())==3).toList();
          if(!exact.isEmpty()) hits=exact;
          if(hits.isEmpty()) return cachedSearch(q);
        }
        storeBatch(hits);
        var ranked =
            hits.stream()
                .map(c -> Map.of("comic", c, "confidence", q.isBlank() ? 0 : confidence(q, c)))
                .sorted(Comparator.comparingInt(m -> -(int) m.get("confidence")))
                .toList();
        return Map.of("online", true, "hits", ranked);
      } catch (RuntimeException ignored) {
      }
    return cachedSearch(q);
  }

  private Map<String,Object> cachedSearch(String query) {
    var rows=db.queryForList("select id,title,aliases,genres,tags from catalogue order by refreshed desc limit 3000");
    if(!query.isBlank()) TitleSearch.narrow(rows,query);
    var ids=rows.stream().limit(40).map(x->x.get("id")).toList();
    if(ids.isEmpty()) return Map.of("online",false,"hits",List.of());
    var matches=db.queryForList("select * from catalogue where id in ("+
        String.join(",", Collections.nCopies(ids.size(),"?"))+")",ids.toArray());
    matches.sort(Comparator.comparingInt(row->ids.indexOf(row.get("id"))));
    return Map.of("online",false,"hits",matches.stream()
        .map(c -> Map.of("comic", c, "confidence", 0)).toList());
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
              "select id from catalogue where refreshed<date_sub(now(),interval ? day) order by"
                  + " refreshed limit 1",
              Long.class,
              Math.max(1, days));
      if (!stale.isEmpty())
        try {
          save(refresh(stale.getFirst()));
        } catch (RuntimeException ignored) {
          db.update("update catalogue set refreshed=now() where id=?", stale.getFirst());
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
