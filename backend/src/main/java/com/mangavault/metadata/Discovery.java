package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import com.mangavault.auth.Owner;
import com.mangavault.common.TitleSearch;
import com.mangavault.library.Library;
import com.mangavault.metadata.MetadataProvider.Comic;
import com.mangavault.metadata.MetadataProvider.BrowsePage;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/discover")
@RequiredArgsConstructor
public class Discovery {
  final JdbcTemplate db;
  final Owner owner;
  final MangaBaka provider;
  final ReleaseClient updates;
  final Catalogue catalogue;
  final Library library;
  final GlobalCharts charts;
  static final Set<String> FORMATS = Set.of("manga", "manhwa", "manhua", "novel");

  record Card(
      Map<String, Object> comic, Map<String, Object> entry, boolean bookmark, boolean favorite) {}

  record Batch(String format, int page, String query) {}

  record Sources(Set<Long> ids, List<String> names, boolean more) {}

  record Shelf(List<Card> cards, List<String> sources, boolean more) {}

  // Cache only public identifiers. Each response is joined to the signed-in reader afresh.
  private final Cache<Batch, Sources> batches =
      Caffeine.newBuilder().maximumSize(128).expireAfterWrite(Duration.ofMinutes(45)).build();

  boolean pull(
      String name, Supplier<BrowsePage> load, Set<Long> ids, List<String> names, boolean search) {
    BrowsePage result;
    try {
      result = load.get();
    } catch (RuntimeException unavailable) {
      return false;
    }
    names.add(name);
    var valid=new ArrayList<Comic>();
    for (Comic c : result.items()) {
      if (!search
          && (c.summary() == null
              || c.summary().isBlank()
              || c.cover() == null
              || c.cover().isBlank()
              || c.genres().isBlank())) continue;
      valid.add(c);
    }
    catalogue.safeBatch(valid).stream().filter(Objects::nonNull).forEach(ids::add);
    return result.more();
  }

  Sources fetch(Batch b) {
    var ids = new LinkedHashSet<Long>();
    var names = new ArrayList<String>();
    boolean more = false;
    if (provider.enabled()) {
      try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
        var second =
            CompletableFuture.supplyAsync(() -> updates.browse(b.format, b.page, b.query), workers);
        more |= pull(
            "MangaBaka",
            () -> provider.browse(b.format, b.page, b.query),
            ids,
            names,
            !b.query.isBlank());
        more |= pull("MangaUpdates", second::join, ids, names, !b.query.isBlank());
        if(!b.query.isBlank()&&b.page==1&&catalogue.sources.settings().kitsu())
          more |= pull("Kitsu",()->new BrowsePage(catalogue.sources.kitsu.search(b.query).stream()
              .filter(c->b.format.equals(c.format())).toList(),false),ids,names,true);
      }
    }
    return new Sources(ids, names, more);
  }

  // Reuse Discover's public, bounded cache. No personal preferences go to either provider.
  public boolean expandPicks(String format, int page) {
    if (!provider.enabled()) return false;
    if (page == 0) return true;
    var formats = List.of("manhwa", "manga", "novel", "manhua");
    int index = page - 1;
    Batch key = format.isEmpty()
        ? new Batch(formats.get(index % formats.size()), 1 + index / formats.size(), "")
        : new Batch(format, page, "");
    Sources sources = batches.get(key, this::fetch);
    if (sources.names.isEmpty()) batches.invalidate(key);
    return sources.more || (format.isEmpty() && page < formats.size());
  }

  static String slots(int n) {
    return String.join(",", Collections.nCopies(n, "?"));
  }

  static boolean yes(Object value) {
    return Boolean.TRUE.equals(value) || value instanceof Number n && n.intValue() != 0;
  }

  private List<Card> project(long account, List<Map<String, Object>> comics) {
    var linked = library.linked(account, comics);
    var result = new ArrayList<Card>();
    for (var c : comics) {
      if(c.get("managed_summary")!=null && Objects.toString(c.get("summary"),"").isBlank())
        c.put("summary",c.get("managed_summary"));
      var e = linked.get(((Number) c.get("id")).longValue());
      boolean bookmark = yes(c.remove("my_bookmark")), favorite = yes(c.remove("my_favorite"));
      result.add(new Card(c, e, bookmark || (e!=null && yes(e.get("bookmark"))), e == null ? favorite : yes(e.get("favorite"))));
    }
    return result;
  }

  static final String SELECT =
      """
      select c.*,r.changed marked_on,r.bookmark my_bookmark,r.favorite my_favorite from catalogue c
      left join reader_marks r on r.manga=c.id and r.owner=?
      """;

  // Use changes in public chapter listings, never individual reading activity.
  public List<Map<String,Object>> trending(String format,int page){
    if(!FORMATS.contains(format)||page<1||page>10000)throw new IllegalArgumentException("Choose a format.");
    return db.queryForList("""
        select c.id,c.title,c.community,c.total,c.cover,c.url,c.format,c.authors,c.genres,c.tags,coalesce(nullif(c.summary,''),c.managed_summary) summary,c.publication
        from discover_pool p join catalogue c on c.id=p.manga
        left join (select manga,count(*) gains from updates_feed
          where detected>=timestampadd(day,-30,now()) and after_total>before_total group by manga) u on u.manga=c.id
        where c.format=? and not exists(select 1 from discovery_bans b where b.manga=c.id)
        order by coalesce(u.gains,0) desc,c.community desc,c.id limit 25 offset ?
        """,format,(page-1)*24);
  }
  public List<Map<String,Object>> trends(String format,int page){
    var rows=trending(format,page);
    if(rows.isEmpty()&&page==1&&provider.enabled()){
      expandPicks(format,1);
      rows=trending(format,page);
    }
    return rows;
  }
  record ChartPage(List<Map<String,Object>> rows,List<String> labels){}
  ChartPage chartPage(String format,int page,boolean local){
    if(page<1||page>10000||!FORMATS.contains(format))throw new IllegalArgumentException("Choose a chart.");
    if(local)return new ChartPage(trending(format,page),List.of("Local · 30 days of chapter updates"));
    var chart=charts.chart(format);
    if(chart.ids().isEmpty())return new ChartPage(List.of(),chart.labels());
    var result=db.queryForList("select c.id,c.title from catalogue c where c.id in ("+slots(chart.ids().size())+
        ") and not exists(select 1 from discovery_bans b where b.manga=c.id)",chart.ids().toArray());
    result.sort(Comparator.comparingInt(c->chart.ids().indexOf(((Number)c.get("id")).longValue())));
    return new ChartPage(result.stream().skip((page-1)*24L).limit(25).toList(),chart.labels());
  }
  @GetMapping("/trending")
  Shelf hot(@RequestParam String format,@RequestParam(defaultValue="1") int page,
      @RequestParam(defaultValue="global") String mode){
    if(!Set.of("global","local").contains(mode))throw new IllegalArgumentException("Choose Global or Local.");
    var chart=mode.equals("local")
        ?new ChartPage(trends(format,page),List.of("Local · 30 days of chapter updates"))
        :chartPage(format,page,false);
    var rows=chart.rows();
    if(rows.isEmpty())return new Shelf(List.of(),chart.labels(),false);
    var ids=rows.stream().limit(24).map(row->((Number)row.get("id")).longValue()).toList();
    var args=new ArrayList<Object>();args.add(owner.id());args.addAll(ids);
    var cards=db.queryForList(SELECT+" where c.id in ("+slots(ids.size())+")",args.toArray());
    cards.sort(Comparator.comparingInt(c->ids.indexOf(((Number)c.get("id")).longValue())));
    return new Shelf(project(owner.id(),cards),chart.labels(),rows.size()>24);
  }
  @GetMapping("/feed")
  Shelf feed(
      @RequestParam String format,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "0") int shuffle,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "false") boolean cached) {
    long account = owner.id();
    String term = q.strip();
    if (!FORMATS.contains(format) || term.length() > 250 || shuffle < 0 || page < 1)
      throw new IllegalArgumentException("Select a valid format, page and query.");
    Batch batch = new Batch(format, page, term);
    Sources sources = cached ? new Sources(Set.of(), List.of(), false) : batches.get(batch, this::fetch);
    if (!cached && sources.names.isEmpty()) batches.invalidate(batch);
    if(!cached && page==1 && !term.isBlank() && (sources.ids.isEmpty() || !TitleSearch.fallback(term).equals(term) && term.matches("(?i).*\\bof\\s+(?!the\\b).*"))) {
      String fallback=TitleSearch.fallback(term);
      if(!fallback.equals(term)) {
        Sources alternate=batches.get(new Batch(format,page,fallback),this::fetch);
        var combined=new LinkedHashSet<>(sources.ids);
        combined.addAll(alternate.ids);
        sources=new Sources(combined,sources.names.isEmpty()?alternate.names:sources.names,sources.more||alternate.more);
      }
    }

    // A remote page contains the union of both providers. Never truncate it or
    // fill short pages with previously seen random rows from the local cache.
    boolean local = sources.names.isEmpty() || (!term.isBlank() && sources.ids.isEmpty() && page==1);
    boolean more = sources.more;
    List<Object> args = new ArrayList<>(List.of(account, format));
    String sql = SELECT + " where c.format=? and not exists(select 1 from discovery_bans ban where ban.manga=c.id)";
    if (local) {
      sql += " and (exists(select 1 from discover_pool p where p.manga=c.id) or r.manga is not null"
          + " or exists(select 1 from entries e where e.owner=? and e.manga=c.id))";
      args.add(account);
      if (!term.isEmpty()) {
        var matches=db.queryForList("select id,title,aliases,genres,tags from catalogue where format=? order by refreshed desc limit 3000",format);
        TitleSearch.discover(matches,term);
        if(matches.isEmpty()) return new Shelf(List.of(),sources.names,false);
        sql+=" and c.id in ("+slots(matches.size())+")";
        for(var candidate:matches) args.add(candidate.get("id"));
      }
    } else {
      if (sources.ids.isEmpty()) return new Shelf(List.of(), sources.names, more);
      sql += " and c.id in (" + slots(sources.ids.size()) + ")";
      args.addAll(sources.ids);
    }
    if (term.isEmpty()) {
      sql += " order by crc32(concat(?,':',c.id)),c.id";
      args.add(account + ":" + shuffle);
    } else {
      sql += " order by c.title=? desc,locate(?,c.title)>0 desc,c.title,c.id";
      args.add(term);
      args.add(term);
    }
    if (local) {
      sql += " limit 25 offset ?";
      args.add((page - 1L) * 24);
    }
    var rows = db.queryForList(sql, args.toArray());
    if (local) {
      more = rows.size() > 24;
      if (more) rows = rows.subList(0,24);
    }
    if (!local && !term.isEmpty()) {
      TitleSearch.discover(rows,term);
    }
    return new Shelf(project(account, rows), sources.names, more);
  }

  @GetMapping("/cards")
  List<Card> cards(@RequestParam List<Long> ids) {
    if (ids.isEmpty() || ids.size() > 100)
      throw new IllegalArgumentException("Select 1–100 records.");
    long account = owner.id();
    List<Object> args = new ArrayList<>();
    args.add(account);
    args.addAll(ids);
    return project(
        account,
        db.queryForList(SELECT + " where c.id in (" + slots(ids.size()) + ")", args.toArray()));
  }

  @GetMapping("/saved")
  List<Card> saved(@RequestParam(defaultValue = "bookmark") String kind,
      @RequestParam(defaultValue = "false") boolean includeLibrary) {
    long account = owner.id();
    if (includeLibrary && "favorite".equals(kind)) {
      // A private entry can exist without a public catalogue record.
      var entries = library.favorites(account);
      var comics = db.queryForList(SELECT + """
          where exists (select 1 from entries e where e.owner=? and e.favorite=true and e.manga=c.id)
          or r.favorite=true order by r.changed desc,c.id
          """, account, account);
      Map<Long,Card> byComic = new LinkedHashMap<>();
      for (var card : project(account, comics))
        byComic.put(((Number)card.comic().get("id")).longValue(), card);
      List<Card> shelf = new ArrayList<>();
      for (var entry : entries) {
        var card = entry.get("manga") instanceof Number n ? byComic.remove(n.longValue()) : null;
        if (card != null) shelf.add(new Card(card.comic(),entry,card.bookmark(),true));
        else if (entry.get("manga")==null) shelf.add(new Card(null,entry,false,true));
      }
      for (var card : byComic.values())
        if (card.entry()==null && card.favorite()) shelf.add(card);
      return shelf;
    }
    String where =
        switch (kind) {
          case "bookmark" -> "r.bookmark=true";
          case "favorite" ->
              "r.favorite=true and not exists(select 1 from entries where owner=r.owner and"
                  + " manga=c.id)";
          default -> throw new IllegalArgumentException("Choose bookmarks or favorites.");
        };
    var cards = project(account,
        db.queryForList(SELECT + " where " + where + " order by r.changed desc", account));
    Set<Object> seen = new HashSet<>();
    var shelf=new ArrayList<>(cards.stream().filter(c -> c.entry()==null || seen.add(c.entry().get("id"))).toList());
    if("bookmark".equals(kind))
      for(var entry:library.localBookmarks(account))
        if(seen.add(entry.get("id"))) shelf.add(new Card(null,entry,true,yes(entry.get("favorite"))));
    return shelf;
  }

  public record Mark(String kind, boolean value, Long revision) {}

  @PutMapping("/{id}/mark")
  @Transactional(isolation = Isolation.READ_COMMITTED)
  void mark(@PathVariable long id, @RequestBody Mark change) {
    long account = owner.id();
    long key = catalogue.canonical(id);
    String field =
        switch (change.kind) {
          case "bookmark" -> "bookmark";
          case "favorite" -> "favorite";
          default -> throw new IllegalArgumentException("Unknown action.");
        };
    // Use the same lock order as add and provider reconciliation, before writing marks.
    var row = db.queryForMap("select * from catalogue where id=? for update", key);
    if (field.equals("favorite")) {
      var entry = library.linked(account, List.of(row)).get(key);
      if (entry != null) {
        long entryId = ((Number) entry.get("id")).longValue();
        if (change.revision == null) throw new IllegalStateException();
        library.lock(account, entryId, change.revision);
        db.update(
            "update entries set favorite=?,revision=revision+1,modified=now(6) where id=? and"
                + " owner=?",
            change.value,
            entryId,
            account);
        db.update("update reader_marks set favorite=false where owner=? and manga=?", account, key);
        return;
      }
    }
    db.update(
        "insert into reader_marks(owner,manga,"
            + field
            + ") values(?,?,?) on duplicate key update "
            + field
            + "=?",
        account,
        key,
        change.value,
        change.value);
    db.update(
        "delete from reader_marks where owner=? and manga=? and bookmark=false and favorite=false",
        account,
        key);
  }

  @PostMapping("/{id}/add")
  @Transactional(isolation = Isolation.READ_COMMITTED)
  long add(@PathVariable long id) {
    long account = owner.id(), key = catalogue.canonical(id);
    var c = db.queryForMap("select * from catalogue where id=? for update", key);
    var existing = library.linked(account, List.of(c)).get(key);
    if (existing != null) return ((Number) existing.get("id")).longValue();
    String title = (String) c.get("title");
    if (db.queryForObject(
            "select count(*) from entries where owner=? and title_key=?",
            Long.class,
            account,
            com.mangavault.importer.Parser.key(title))
        > 0) title += " (" + c.get("format") + ")";
    return library.add(account, new Library.Add(title, "", key));
  }
}
