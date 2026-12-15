package com.mangavault.recommendation;

import static com.mangavault.importer.Parser.*;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class Ranking implements RecommendationProvider {
  final JdbcTemplate db;

  static List<String> tokens(Map<String, Object> c, String field) {
    return Arrays.stream(Objects.toString(c.get(field), "").split(", "))
        .map(String::strip)
        .filter(x -> !x.isBlank())
        .toList();
  }

  static final Map<String, Double> WEIGHTS =
      Map.of("tags", .40, "genres", .32, "authors", .16, "format", .12);

  public List<Map<String, Object>> recommend(long owner) {
    var profile = new HashMap<String, Double>();
    var existing = new HashSet<String>();
    for (var row :
        db.queryForList(
            """
            select e.title,c.title canonical,c.aliases,c.format,coalesce(e.tag_override,c.tags) tags,coalesce(e.genre_override,c.genres) genres,c.authors,
             (case when e.rating is null then 1 else (e.rating-2.5)*1.5 end + e.favorite*2 + (e.status='Completed')*0.5) affinity
            from entries e left join catalogue c on c.id=e.manga where e.owner=?
            union all select c.title,c.title,c.aliases,c.format,c.tags,c.genres,c.authors,
             if(f.reaction='like',3,-2) from feedback f join catalogue c on c.id=f.manga where owner=? and reaction in ('like','dislike')
            """,
            owner,
            owner)) {
      for (String name : List.of("title", "canonical", "aliases"))
        for (String s : tokens(row, name)) existing.add(fuzzy(s));
      for (String field : WEIGHTS.keySet())
        for (String v : tokens(row, field))
          profile.merge(field + key(v), ((Number) row.get("affinity")).doubleValue(), Double::sum);
    }
    var candidates =
        db.queryForList(
            """
            select c.* from catalogue c left join entries e on e.manga=c.id and e.owner=?
            left join feedback f on f.manga=c.id and f.owner=? where e.id is null and f.reaction is null
            order by c.community desc limit 1000
            """,
            owner,
            owner);
    candidates.removeIf(
        c ->
            existing.contains(fuzzy((String) c.get("title")))
                || tokens(c, "aliases").stream()
                    .map(com.mangavault.importer.Parser::fuzzy)
                    .anyMatch(existing::contains));
    for (var c : candidates) {
      double sum = 0, max = 0;
      List<String> reasons = new ArrayList<>();
      for (String field : List.of("genres", "tags", "authors", "format")) {
        var values = tokens(c, field);
        if (values.isEmpty()) continue;
        double weight = WEIGHTS.get(field);
        max += weight;
        double overlap = 0;
        for (String v : values) {
          double strength = profile.getOrDefault(field + key(v), 0d);
          if (strength > 0 && reasons.size() < 4) reasons.add(v);
          overlap += Math.copySign(Math.log1p(Math.abs(strength)), strength);
        }
        sum +=
            weight
                * Math.copySign(Math.log1p(Math.abs(overlap) / Math.sqrt(values.size())), overlap)
                / 2;
      }
      c.put("score", max == 0 ? 0 : Math.round(100 * Math.tanh(Math.max(0, sum / max))));
      c.put(
          "reason",
          reasons.isEmpty()
              ? "Explore beyond your shelf"
              : "Shared interests · " + String.join(" · ", reasons));
    }
    return candidates.stream()
        .sorted(Comparator.comparingLong(c -> -((Number) c.get("score")).longValue()))
        .limit(30)
        .toList();
  }
}
