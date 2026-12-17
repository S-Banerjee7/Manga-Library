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
    return batch(owner, "", List.of()).stream().limit(30).toList();
  }

  public List<Map<String,Object>> batch(long owner, String format, List<Long> seen) {
    var profile = new HashMap<String, Double>();
    var existing = new HashSet<String>();
    for (var row :
        db.queryForList(
            """
            select e.title,c.title canonical,c.aliases,c.format,coalesce(e.tag_override,c.tags) tags,coalesce(e.genre_override,c.genres) genres,c.authors,
             (case when e.rating is null then 1 else (e.rating-2.5)*1.5 end + e.favorite*2 + (e.status='Completed')*0.5) affinity
            from entries e left join catalogue c on c.id=e.manga where e.owner=?
            union all select c.title,c.title,c.aliases,c.format,c.tags,c.genres,c.authors,
             if(m.favorite,3,0)+if(m.bookmark,1.5,0) from reader_marks m join catalogue c on c.id=m.manga
             where m.owner=? and (m.favorite or m.bookmark)
            union all select c.title,c.title,c.aliases,c.format,c.tags,c.genres,c.authors,
             if(f.reaction='like',3,-2) from feedback f join catalogue c on c.id=f.manga where owner=? and reaction in ('like','dislike')
            """,
            owner,owner,
            owner)) {
      for (String name : List.of("title", "canonical", "aliases"))
        for (String s : tokens(row, name)) existing.add(fuzzy(s));
      for (String field : WEIGHTS.keySet())
        for (String v : tokens(row, field))
          profile.merge(field + key(v), ((Number) row.get("affinity")).doubleValue(), Double::sum);
    }
    String sql = """
        select c.id,c.title,c.aliases,c.format,c.genres,c.tags,c.authors,c.cover,c.url,c.publication,c.community,c.total from catalogue c left join entries e on e.manga=c.id and e.owner=?
        left join feedback f on f.manga=c.id and f.owner=? where e.id is null and f.reaction is null
        and not exists(select 1 from discovery_bans b where b.manga=c.id)
        """;
    var args = new ArrayList<Object>(List.of(owner, owner));
    if (!format.isBlank()) {
      sql += " and c.format=?";
      args.add(format);
    }
    if (!seen.isEmpty()) {
      sql += " and c.id not in ("+String.join(",", Collections.nCopies(seen.size(), "?"))+")";
      args.addAll(seen);
    }
    var candidates = db.queryForList(sql+" order by c.community desc,c.id limit 1000",args.toArray());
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
        .limit(31)
        .toList();
  }
}
