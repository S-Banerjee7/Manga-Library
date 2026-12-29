package com.mangavault.recommendation;

import com.mangavault.auth.Owner;
import com.mangavault.metadata.Catalogue;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
class DiscoverApi {
  final Owner owner;
  final Catalogue catalogue;
  final RecommendationProvider ranking;
  final com.mangavault.metadata.Discovery discovery;
  final JdbcTemplate db;

  @GetMapping("/explore")
  Object search(@RequestParam(defaultValue = "") String q) {
    return catalogue.search(q.strip());
  }

  @PostMapping("/library/{id}/sync")
  void sync(@PathVariable long id) {
    catalogue.queue(owner.id(), id);
  }

  @GetMapping("/recommendations")
  Object recommend() {
    long id = owner.id();
    if(!ranking.hasPreferences(id))return List.of();
    catalogue.search("");
    return ranking.recommend(id);
  }

  record Selection(String format, int page, List<Long> seen) {}

  @PostMapping("/recommendations/more")
  Object more(@RequestBody Selection selection) {
    long id = owner.id();
    String format = selection.format();
    if (format == null || !Set.of("", "manga","manhwa","manhua","novel").contains(format)
        || selection.page() < 0 || selection.page() > 10000 || selection.seen() == null
        || selection.seen().size() > 6000 || selection.seen().stream().anyMatch(Objects::isNull))
      throw new IllegalArgumentException("Choose a format or refresh your picks.");
    if(!ranking.hasPreferences(id))return Map.of("items",List.of(),"more",false,"needsPreferences",true);
    if (selection.page() == 0 && db.queryForObject(
        "select count(*) from (select id from catalogue limit 60) pool",Integer.class)<60) catalogue.search("");
    boolean remote = discovery.expandPicks(format, selection.page());
    var ranked = ranking.batch(id,format,selection.seen());
    return Map.of("items",ranked.stream().limit(30).toList(),"more",remote || ranked.size()>30);
  }

  @PostMapping("/feedback/{id}")
  void feedback(@PathVariable long id, @RequestParam String reaction) {
    if (!Set.of("like", "dislike", "hide").contains(reaction))
      throw new IllegalArgumentException("Unknown reaction");
    db.update(
        "insert into feedback values(?,?,?) on duplicate key update reaction=?",
        owner.id(),
        id,
        reaction,
        reaction);
  }
}
