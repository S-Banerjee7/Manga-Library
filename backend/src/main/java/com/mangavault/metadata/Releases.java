package com.mangavault.metadata;

import com.mangavault.auth.Owner;
import com.mangavault.importer.Parser;
import com.mangavault.library.Library;
import com.mangavault.metadata.ReleaseClient.Release;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class Releases {
  final JdbcTemplate db;
  final ReleaseClient client;
  final MetadataProvider provider;
  final ObjectMapper mapper;

  public static BigDecimal order(String s) {
    String[] pieces = s.split("\\s*[-–]\\s*");
    var value = Parser.number(pieces.length == 2 ? pieces[1] : s);
    return value == null ? BigDecimal.valueOf(-1) : value;
  }

  static List<Release> sorted(Collection<Release> rows) {
    Map<String, Release> unique = new LinkedHashMap<>();
    for (var r : rows) unique.putIfAbsent(r.label(), r);
    return unique.values().stream()
        .sorted(Comparator.comparing((Release r) -> order(r.label())).reversed())
        .toList();
  }

  public void source(long id, String url, boolean disabled, String manual) {
    String site = ReleaseClient.url(url), key = ReleaseClient.identify(site);
    if (disabled) {
      key = "off";
      site = null;
    } else if (key != null && key.startsWith("mb:")) key = null;
    if (manual != null && !manual.isBlank() && key != null && !"custom".equals(key) && !disabled)
      throw new IllegalArgumentException("Clear manual chapters or remove the automatic URL.");
    boolean local = "custom".equals(key) || (key == null && manual != null && !manual.isBlank());
    if (local) {
      key = "local:" + id;
      var rows = new ArrayList<Release>();
      for (var line : Objects.toString(manual, "").split("[,\\n]")) {
        String ch = Parser.clean(line).replaceFirst("(?i)^ch(?:apter)?\\.?\\s+", "");
        if (ch.isBlank()) continue;
        if (ch.length() > 100 || rows.size() >= 10000)
          throw new IllegalArgumentException("Use up to 10,000 short chapter labels.");
        rows.add(new Release(ch, "", ""));
      }
      store(key, sorted(rows), null);
    } else db.update("delete from release_feeds where feed_key=?", "local:" + id);
    db.update("update entries set source_url=?,feed_override=? where id=?", site, key, id);
  }

  public List<Release> read(String key) {
    if (key == null) return List.of();
    var rows =
        db.queryForList(
            "select releases from release_feeds where feed_key=? and releases is not null",
            String.class,
            key);
    return rows.isEmpty()
        ? List.of()
        : Arrays.asList(mapper.readValue(rows.getFirst(), Release[].class));
  }

  void store(String key, List<Release> items, Integer next) {
    String latest =
        items.stream()
            .filter(r -> order(r.label()).signum() >= 0)
            .map(Release::label)
            .findFirst()
            .orElse(null);
    db.update(
        """
        insert into release_feeds(feed_key,latest,releases,checked,due,next_page)
        values(?,?,?,now(),timestampadd(hour,8,now()),?) as n
        on duplicate key update latest=n.latest,releases=n.releases,checked=n.checked,due=n.due,next_page=n.next_page,problem=null,priority_at=null
        """,
        key,
        latest,
        mapper.writeValueAsString(items),
        next);
  }

  public void queue(String key) {
    if (key == null || !(key.startsWith("mu:") || key.startsWith("dex:")) || !provider.enabled())
      return;
    db.update(
        """
         insert into release_feeds(feed_key,priority_at) values(?,now()) on duplicate key update
         priority_at=now(),due=if(checked is null or checked<timestampadd(minute,-5,now()),now(),due)
        """,
        key);
  }

  @Scheduled(initialDelay = 6000, fixedDelay = 4000)
  void sync() {
    if (!provider.enabled()) return;
    var keys =
        db.queryForList(
            """
             select distinct s.feed, f.priority_at,f.due from reading_sources s left join release_feeds f on s.feed=f.feed_key
             where (s.feed like 'mu:%' or s.feed like 'dex:%') and (f.due is null or f.due<=now())
             order by f.priority_at desc, f.due, s.feed limit 1
            """);
    if (!keys.isEmpty()) load((String) keys.getFirst().get("feed"), false);
  }

  synchronized void load(String key, boolean more) {
    if (key == null || !provider.enabled() || !(key.startsWith("mu:") || key.startsWith("dex:")))
      return;
    var state =
        db.queryForList(
            "select next_page,due>now() fresh from release_feeds where feed_key=?", key);
    if (!more && !state.isEmpty() && ((Number) state.getFirst().get("fresh")).intValue() != 0)
      return;
    Integer page =
        more
            ? (state.isEmpty() ? null : (Integer) state.getFirst().get("next_page"))
            : Integer.valueOf(1);
    if (page == null) return;
    try {
      var batch = client.page(key, page);
      var rows = new ArrayList<>(batch.items());
      var old = read(key);
      if (!more && rows.isEmpty() && !old.isEmpty()) throw new IllegalStateException();
      if (more || batch.more()) rows.addAll(old);
      Integer next = batch.more() ? Integer.valueOf(page + 1) : null;
      if (!more
          && batch.more()
          && !old.isEmpty()
          && batch.items().stream().anyMatch(i -> i.label().equals(old.getFirst().label())))
        next = (Integer) state.getFirst().get("next_page");
      store(key, sorted(rows), next);
    } catch (RuntimeException ex) {
      db.update(
          """
          insert into release_feeds(feed_key,due,problem) values(?,timestampadd(minute,30,now()),'Source unavailable. Retrying later.') as n
          on duplicate key update due=n.due,problem=n.problem,priority_at=null
          """,
          key);
    }
  }

  Map<String, Object> info(String key) {
    Map<String, Object> res = new HashMap<>();
    res.put("enabled", provider.enabled());
    res.put("url", ReleaseClient.link(key));
    res.put("items", read(key));
    res.put(
        "more",
        key != null
            && Boolean.TRUE.equals(
                db.queryForObject(
                    "select count(*)>0 from release_feeds where feed_key=? and next_page is not"
                        + " null",
                    Boolean.class,
                    key)));
    return res;
  }
}

@RestController
@RequiredArgsConstructor
class ReleaseApi {
  final Owner owner;
  final Library library;
  final Releases releases;
  final ReleaseClient client;
  final Catalogue catalogue;
  final MetadataProvider provider;

  String key(long id) {
    return (String) library.one(owner.id(), id).get("feed");
  }

  @GetMapping("/api/library/{id}/releases")
  Object list(@PathVariable long id) {
    return releases.info(key(id));
  }

  @PostMapping("/api/library/{id}/releases")
  Object refresh(@PathVariable long id, @RequestParam(defaultValue = "false") boolean more) {
    String k = key(id);
    if (more) releases.load(k, true);
    else {
      releases.queue(k);
      releases.load(k, false);
    }
    return releases.info(k);
  }

  @PostMapping("/api/sources/lookup")
  Object lookup(@RequestBody Map<String, String> req) {
    String k = ReleaseClient.identify(req.get("url"));
    if (k == null || k.equals("custom"))
      throw new IllegalArgumentException(
          "This site can be saved as a reading link. Use a MangaBaka, MangaUpdates or MangaDex link"
              + " for automatic details.");
    if (!k.startsWith("mb:")) return client.metadata(k);
    try {
      var comic = provider.get(Long.parseLong(k.substring(3)));
      catalogue.save(comic);
      return Map.of(
          "title",
          comic.title(),
          "summary",
          comic.summary(),
          "genre",
          comic.genres(),
          "tags",
          comic.tags(),
          "manga",
          comic.id(),
          "publication",
          comic.publication());
    } catch (RuntimeException ex) {
      throw new IllegalArgumentException("MangaBaka could not load that series.");
    }
  }
}
