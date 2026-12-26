package com.mangavault.recommendation;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class RankingTest {
  @Test
  void favoriteBeatsUnrelatedAndAliasIsExcluded() {
    var db = mock(JdbcTemplate.class);
    Map<String, Object> favorite =
        Map.of("title", "Source", "aliases", "Alias", "genres", "fantasy", "affinity", 4);
    when(db.queryForList(anyString(), eq(1L), eq(1L))).thenReturn(List.of(favorite));
    var candidates = new ArrayList<Map<String, Object>>();
    for (String name : List.of("Random", "Similar", "Alias"))
      candidates.add(
          new HashMap<>(
              Map.of("title", name, "genres", name.equals("Similar") ? "fantasy" : "sport")));
    when(db.queryForList(contains("from catalogue c left join entries"), eq(1L), eq(1L)))
        .thenReturn(candidates);
    var ranked = new Ranking(db).recommend(1);
    assertEquals(1, ranked.size());
    assertEquals("Similar", ranked.getFirst().get("title"));
  }
}
