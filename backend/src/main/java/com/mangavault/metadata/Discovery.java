package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import com.mangavault.auth.Owner;
import com.mangavault.library.Library;
import com.mangavault.metadata.MetadataProvider.Comic;
import java.time.*;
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
  static final Set<String> FORMATS = Set.of("manga", "manhwa", "manhua", "novel");

  record Card(
      Map<String, Object> comic, Map<String, Object> entry, boolean bookmark, boolean favorite) {}

  record Batch(String format, int page, String query) {}

  record Sources(Set<Long> ids, List<String> names) {}

  record Shelf(List<Card> cards, List<String> sources) {}

  // Cache only public identifiers. Each response is joined to the signed-in reader afresh.
  private final Cache<Batch, Sources> batches =
      Caffeine.newBuilder().maximumSize(128).expireAfterWrite(Duration.ofMinutes(45)).build();

  void pull(
      String name, Supplier<List<Comic>> load, Set<Long> ids, List<String> names, boolean search) {
    List<Comic> items;
    try {
      items = load.get();
    } catch (RuntimeException unavailable) {
      return;
    }
    names.add(name);
    for (Comic c : items) {
      if (!search
          && (c.summary() == null
              || c.summary().isBlank()
              || c.cover() == null
              || c.cover().isBlank()
              || c.genres().isBlank())) continue;
      ids.add(catalogue.storeForDiscovery(c));
    }
  }

  Sources fetch(Batch b) {
    var ids = new LinkedHashSet<Long>();
    var names = new ArrayList<String>();
    if (provider.enabled()) {
      try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
        var second =
            CompletableFuture.supplyAsync(() -> updates.browse(b.format, b.page, b.query), workers);
        pull(
            "MangaBaka",
            () -> provider.browse(b.format, b.page, b.query),
            ids,
            names,
            !b.query.isBlank());
        pull("MangaUpdates", second::join, ids, names, !b.query.isBlank());
      }
    }
    return new Sources(ids, names);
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
      var e = linked.get(((Number) c.get("id")).longValue());
      boolean bookmark = yes(c.remove("my_bookmark")), favorite = yes(c.remove("my_favorite"));
      result.add(new Card(c, e, bookmark, e == null ? favorite : yes(e.get("favorite"))));
    }
    return result;
  }

  static final String SELECT =
      """
      select c.*,r.bookmark my_bookmark,r.favorite my_favorite from catalogue c
      left join reader_marks r on r.manga=c.id and r.owner=?
      """;

  @GetMapping("/feed")
  Shelf feed(
      @RequestParam String format,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "0") int shuffle) {
    long account = owner.id();
    String term = q.strip();
    if (!FORMATS.contains(format) || term.length() > 250 || shuffle < 0)
      throw new IllegalArgumentException("Select a format and a shorter query.");
    long halfHour = Instant.now().getEpochSecond() / 1800;
    int page = term.isEmpty() ? 1 + Math.floorMod(halfHour / 8 + shuffle / 3, 8) : 1;
    Batch batch = new Batch(format, page, term);
    Sources sources = batches.get(batch, this::fetch);
    if (sources.names.isEmpty()) batches.invalidate(batch);
    List<Object> args = new ArrayList<>(List.of(account, format));
    String sql =
        SELECT
            + " left join discover_pool p on p.manga=c.id where c.format=? and not exists(select 1"
            + " from discovery_bans ban where ban.manga=c.id) ";
    String fresh = "false";
    if (!sources.ids.isEmpty()) {
      fresh = "c.id in (" + slots(sources.ids.size()) + ")";
    }
    if (term.isEmpty()) {
      sql +=
          " and p.manga is not null and length(c.cover)>0 and length(c.summary)>0 order by ("
              + fresh
              + ") desc,crc32(concat(?,':',c.id)) limit 24";
      args.addAll(sources.ids);
      args.add(account + ":" + halfHour + ":" + shuffle);
    } else {
      sql +=
          " and ("
              + fresh
              + " or ((p.manga is not null or r.manga is not null or exists(select 1 from entries"
              + " where owner=? and manga=c.id)) and locate(?,concat_ws('"
              + " ',c.title,c.aliases,c.genres,c.tags))>0)) order by c.title=?"
              + " desc,locate(?,c.title)>0 desc,c.title limit 60";
      args.addAll(sources.ids);
      args.add(account);
      args.add(term);
      args.add(term);
      args.add(term);
    }
    var rows = db.queryForList(sql, args.toArray());
    if (!term.isEmpty()) {
      String match = com.mangavault.importer.Parser.fuzzy(term);
      rows.removeIf(
          r ->
              !com.mangavault.importer.Parser.fuzzy(
                      r.get("title")
                          + " "
                          + r.get("aliases")
                          + " "
                          + r.get("genres")
                          + " "
                          + r.get("tags"))
                  .contains(match));
    }
    return new Shelf(project(account, rows), sources.names);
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
  List<Card> saved(@RequestParam(defaultValue = "bookmark") String kind) {
    long account = owner.id();
    String where =
        switch (kind) {
          case "bookmark" -> "r.bookmark=true";
          case "favorite" ->
              "r.favorite=true and not exists(select 1 from entries where owner=r.owner and"
                  + " manga=c.id)";
          default -> throw new IllegalArgumentException("Choose bookmarks or favorites.");
        };
    return project(
        account, db.queryForList(SELECT + " where " + where + " order by r.changed desc", account));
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
