package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class SourceSafetyTest {
  @Test void optionalCatalogue(){
    var json=new ObjectMapper();
    String row="""
      {"type":"manga","id":"12","attributes":{"canonicalTitle":"Cloud Library",
       "subtype":"manhwa","titles":{"en":"Clouds"},"chapterCount":25,"status":"current"}}
      """;
    var sample=Kitsu.parse(json.readTree(row));
    assertEquals("Clouds",sample.aliases());
    assertEquals(25,sample.total().intValue());
    assertEquals("ongoing",sample.publication());
    assertTrue(sample.id()<9007199254740991L);
    assertNull(Kitsu.parse(json.readTree(row.replace("12","../12"))));
    assertNull(Kitsu.parse(json.readTree(row.replace("manhwa","anime"))));
    assertEquals(Catalogue.status("releasing"),Catalogue.status("ongoing"));
    assertNotEquals(Catalogue.status("hiatus"),Catalogue.status("cancelled"));
    assertEquals(0,Catalogue.status("unknown"));
  }
}
