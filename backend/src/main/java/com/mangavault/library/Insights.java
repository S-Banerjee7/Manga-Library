package com.mangavault.library;

import com.mangavault.auth.Owner;
import com.mangavault.metadata.Releases;
import java.math.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class Insights {
  final Owner owner;
  final JdbcTemplate db;

  record Count(String name, int value) {}

  static List<Count> rank(Map<String, Integer> map) {
    return map.entrySet().stream()
        .sorted(
            Map.Entry.<String, Integer>comparingByValue()
                .reversed()
                .thenComparing(Map.Entry::getKey))
        .limit(10)
        .map(x -> new Count(x.getKey(), x.getValue()))
        .toList();
  }

  static void add(Map<String, Integer> target, String name) {
    if (name != null && !name.isBlank()) target.merge(name.strip(), 1, Integer::sum);
  }

  @GetMapping("/api/insights")
  Object report(
      @RequestParam(defaultValue = "30") int days,
      @RequestParam(defaultValue = "UTC") String zone) {
    if (!Set.of(7, 30, 90, 365).contains(days))
      throw new IllegalArgumentException("Choose a time period.");
    ZoneId tz;
    try {
      tz = ZoneId.of(zone);
    } catch (DateTimeException ex) {
      tz = ZoneOffset.UTC;
    }
    long account = owner.id();
    LocalDate today = LocalDate.now(tz), first = today.minusDays(days - 1);
    var series =
        db.queryForList(
            """
            select e.id,e.title,e.chapter,c.title canonical,coalesce(c.format,e.edition,'Unknown') kind,
              coalesce(e.genre_override,c.genres) genre,coalesce(e.tag_override,c.tags) tags,
              coalesce(e.publication_override,c.publication,'unknown') publication,rf.latest,rf.problem,
              e.manga,e.favorite,e.rating,e.sync_state
            """
                + Library.FROM
                + " where e.owner=?",
            account);
    var genres = new HashMap<String, Integer>();
    var tags = new HashMap<String, Integer>();
    var formats = new HashMap<String, Integer>();
    var publications = new HashMap<String, Integer>();
    var gaps = new LinkedHashMap<String, Integer>();
    int started = 0, matched = 0, rated = 0, favorites = 0;
    for (var row : series) {
      add(formats, (String) row.get("kind"));
      add(publications, (String) row.get("publication"));
      add(genres, (String) row.get("genre"));
      for (String tag : Objects.toString(row.get("tags"), "").split(",")) add(tags, tag);
      if (row.get("manga") != null && "matched".equals(row.get("sync_state"))) matched++;
      if (row.get("rating") != null) rated++;
      if (Boolean.TRUE.equals(row.get("favorite"))
          || "1".equals(String.valueOf(row.get("favorite")))) favorites++;
      String label = (String) row.get("chapter");
      if (!label.isBlank()) started++;
      var read = Releases.order(label);
      var latest = Releases.order(Objects.toString(row.get("latest"), ""));
      add(
          gaps,
          row.get("problem") != null
              ? "Check failed"
              : latest.signum() < 0
                  ? "No listed release"
                  : read.signum() < 0
                      ? "No numeric progress"
                      : Releases.compare((String) row.get("latest"), label) > 0
                          ? "New chapters"
                          : Releases.compare((String) row.get("latest"), label) < 0
                              ? "Source behind"
                              : "Caught up");
    }
    var activity =
        db.queryForList(
            """
            select h.entry_id,h.previous,h.current_label,unix_timestamp(h.happened) event_time,coalesce(c.title,e.title) title
            from history h join entries e on e.id=h.entry_id left join catalogue c on c.id=e.manga
            where e.owner=? and h.source='manual' and h.undone=false and h.happened>=from_unixtime(?) order by h.happened
            """,
            account,
            first.atStartOfDay(tz).toEpochSecond());
    var daily = new TreeMap<LocalDate, Integer>();
    var active = new HashMap<Long, Integer>();
    var names = new HashMap<Long, String>();
    BigDecimal gain = BigDecimal.ZERO;
    int streak = 0, best = 0;
    for (var row : activity) {
      LocalDate day =
          Instant.ofEpochSecond(((Number) row.get("event_time")).longValue())
              .atZone(tz)
              .toLocalDate();
      daily.merge(day, 1, Integer::sum);
      Long id = ((Number) row.get("entry_id")).longValue();
      active.merge(id, 1, Integer::sum);
      names.put(id, (String) row.get("title"));
      var before = Releases.order((String) row.get("previous"));
      var after = Releases.order((String) row.get("current_label"));
      if (before.signum() >= 0 && after.compareTo(before) > 0)
        gain = gain.add(after.subtract(before));
    }
    var trend = new LinkedHashMap<LocalDate, Integer>();
    int step = days == 365 ? 14 : days == 90 ? 3 : 1;
    for (int i = 0; i < days; i++) {
      int updates = daily.getOrDefault(first.plusDays(i), 0);
      streak = updates == 0 ? 0 : streak + 1;
      best = Math.max(best, streak);
      trend.merge(first.plusDays(i / step * step), updates, Integer::sum);
    }
    var result = new LinkedHashMap<String, Object>();
    result.put("started", started);
    result.put("matched", matched);
    result.put("favorites", favorites);
    result.put("rated", rated);
    result.put("genres", rank(genres));
    result.put("tags", rank(tags));
    result.put("formats", rank(formats));
    result.put("publications", rank(publications));
    result.put("gaps", rank(gaps));
    result.put("updates", activity.size());
    result.put("titles", active.size());
    result.put("gain", gain.stripTrailingZeros());
    result.put("activeDays", daily.size());
    result.put("best", best);
    result.put("step", step);
    result.put(
        "trend",
        trend.entrySet().stream()
            .map(e -> new Count(e.getKey().toString(), e.getValue()))
            .toList());
    result.put(
        "leaders",
        active.entrySet().stream()
            .sorted(Map.Entry.<Long, Integer>comparingByValue().reversed())
            .limit(5)
            .map(
                e -> Map.of("id", e.getKey(), "name", names.get(e.getKey()), "value", e.getValue()))
            .toList());
    return result;
  }
}
