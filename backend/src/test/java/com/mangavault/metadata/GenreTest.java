package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class GenreTest {
  @Test
  void reportedTotalsAcceptNumbersAndNumericStringsOnly() {
    var mapper = new ObjectMapper();
    assertEquals(115, MangaBaka.chapters(mapper.readTree("{\"total_chapters\":\"115\"}")));
    assertEquals(115, MangaBaka.chapters(mapper.readTree("{\"total_chapters\":115}")));
    assertNull(MangaBaka.chapters(mapper.readTree("{\"total_chapters\":\"1-15\"}")));
    assertNull(MangaBaka.chapters(mapper.readTree("{}")));
  }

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
