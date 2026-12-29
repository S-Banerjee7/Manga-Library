package com.mangavault.recommendation;

import static com.mangavault.importer.Parser.*;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class Ranking implements RecommendationProvider {
  final JdbcTemplate db;

  public static List<String> tokens(Map<String, Object> c, String field) {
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

  public record Preferences(Map<String,Double> profile, Set<String> existing) {
    boolean ready(){return profile.values().stream().anyMatch(weight -> weight>0);}
  }
  public boolean hasPreferences(long owner) {return preferences(owner).ready();}
  public Preferences preferences(long owner) {
    var profile = new HashMap<String, Double>();
    var existing = new HashSet<String>();
    for (var row :
        db.queryForList(
            """
            select e.title,c.title canonical,c.aliases,c.format,coalesce(e.tag_override,c.tags) tags,coalesce(e.genre_override,c.genres) genres,c.authors,
             (case when e.status='Dropped' then -3 when e.rating<=2 then -2.5
              else coalesce((e.rating-3)*1.5,0) + e.favorite*3 + e.local_bookmark
              + case when e.status in ('Completed','Rereading') then 1
                     when e.status='Reading' and e.last_read is not null then 0.5 else 0 end end) affinity
            from entries e left join catalogue c on c.id=e.manga where e.owner=?
            union all select c.title,c.title,c.aliases,c.format,c.tags,c.genres,c.authors,signals.weight
            from (
              select r.owner,r.manga,if(r.favorite,3,0)+if(r.bookmark,1.5,0) weight from reader_marks r
              where (r.favorite or r.bookmark) and not exists(select 1 from entries m
                where m.owner=r.owner and m.manga=r.manga and (m.status='Dropped' or m.rating<=2))
              union all select owner,manga,if(reaction='like',3,-4) from feedback where reaction in ('like','dislike')
            ) signals join catalogue c on c.id=signals.manga where signals.owner=?
            """,
            owner,owner)) {
      for (String name : List.of("title", "canonical", "aliases"))
        for (String s : tokens(row, name)) existing.add(fuzzy(s));
      for (String field : WEIGHTS.keySet())
        for (String v : tokens(row, field))
          profile.merge(field + key(v), ((Number) row.get("affinity")).doubleValue(), Double::sum);
    }
    return new Preferences(profile, existing);
  }

  public List<Map<String,Object>> batch(long owner, String format, List<Long> seen) {
    var prefs=preferences(owner);
    if(!prefs.ready()) return List.of();
    var profile=prefs.profile();
    var existing=prefs.existing();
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
    var candidates = new ArrayList<>(db.queryForList(sql+" order by c.community desc,c.id limit 1000",args.toArray()));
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
      // A sparse record matching only format should not outrank a genre or author match.
      c.put("score", Math.round(100 * Math.tanh(Math.max(0, sum / Math.max(.55,max)))));
      c.put(
          "reason",
          reasons.isEmpty()
              ? "Explore beyond your shelf"
              : "Shared interests · " + String.join(" · ", reasons));
    }
    return candidates.stream()
        .filter(c -> ((Number)c.get("score")).longValue()>0)
        .sorted(Comparator.comparingLong(c -> -((Number) c.get("score")).longValue()))
        .limit(31)
        .toList();
  }
}
