package com.mangavault.metadata;

import static com.mangavault.importer.Parser.*;
import static com.mangavault.metadata.MetadataProvider.Comic;

import java.util.*;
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
  final MetadataProvider provider;

  @Value("${vault.refresh-days}")
  int days;

  final org.springframework.transaction.support.TransactionTemplate tx;

  public void save(Comic c) {
    tx.executeWithoutResult(
        status -> {
          if (c.total() != null)
            db.update(
                "insert into updates_feed(manga,before_total,after_total) select id,total,? from"
                    + " catalogue where id=? and total<?",
                c.total(),
                c.id(),
                c.total());
          upsert(c);
        });
  }

  private void upsert(Comic c) {
    db.update(
        """
        insert into catalogue(id,title,aliases,format,genres,tags,authors,artists,summary,cover,url,published,publication,community,total,mu_id)
        values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) as n on duplicate key update title=n.title,aliases=n.aliases,format=n.format,
        genres=n.genres,tags=n.tags,authors=n.authors,artists=n.artists,summary=n.summary,cover=n.cover,url=n.url,published=n.published,
        publication=n.publication,community=n.community,total=n.total,mu_id=coalesce(n.mu_id,catalogue.mu_id),refreshed=now(6)
        """,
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
    if (provider.enabled())
      try {
        var hits = provider.search(q);
        hits.forEach(this::save);
        var ranked =
            hits.stream()
                .map(c -> Map.of("comic", c, "confidence", q.isBlank() ? 0 : confidence(q, c)))
                .sorted(Comparator.comparingInt(m -> -(int) m.get("confidence")))
                .toList();
        return Map.of("online", true, "hits", ranked);
      } catch (RuntimeException ignored) {
      }
    return Map.of(
        "online",
        false,
        "hits",
        db
            .queryForList(
                "select * from catalogue where locate(?,concat_ws('"
                    + " ',title,aliases,genres,tags,authors))>0 limit 40",
                q)
            .stream()
            .map(c -> Map.of("comic", c, "confidence", 0))
            .toList());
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
    if (!provider.enabled()) return;
    var rows =
        db.queryForList(
            "select id,title,manga,attempts from entries where sync_state in ('queued','retry') and"
                + " next_check<=now() order by next_check limit 1");
    if (rows.isEmpty()) {
      var stale =
          db.queryForList(
              "select id from catalogue where refreshed<date_sub(now(),interval ? day) order by"
                  + " refreshed limit 1",
              Long.class,
              Math.max(1, days));
      if (!stale.isEmpty())
        try {
          save(provider.get(stale.getFirst()));
        } catch (RuntimeException ignored) {
        }
      return;
    }
    var row = rows.getFirst();
    long id = (long) row.get("id");
    String title = (String) row.get("title");
    try {
      if (row.get("manga") != null) {
        save(provider.get((long) row.get("manga")));
        finish(id, title, (long) row.get("manga"));
        return;
      }
      boolean novel = key(title).endsWith(" novel");
      String searchTitle = novel ? title.substring(0, title.length() - 6).strip() : title;
      var hits = provider.search(searchTitle);
      hits.forEach(this::save);
      var exact =
          hits.stream()
              .filter(c -> novel == "novel".equals(c.format()))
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
  }
}
