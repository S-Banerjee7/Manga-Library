package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class GenreTest {
  @Test
  void genericLabelsKeepUnderscoresWhileProviderGenresMatchTheDump() throws Exception {
    var mapper = new ObjectMapper();
    var live =
        mapper.readTree(
            """
            {"genres":["school_life","martial_arts","sci-fi"],"tags":["A_B"]}
            """);
    var dump =
        mapper.readTree(
            """
            {"genres":["School Life","Martial Arts","Sci-fi"]}
            """);
    assertTrue(MangaBaka.join(live, "genres").equalsIgnoreCase(MangaBaka.join(dump, "genres")));
    assertEquals("A_B", MangaBaka.join(live, "tags"));
  }
}
