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
    catalogue.search("");
    return ranking.recommend(id);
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
