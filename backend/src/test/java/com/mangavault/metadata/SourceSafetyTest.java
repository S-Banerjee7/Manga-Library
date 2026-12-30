package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class SourceSafetyTest {
  @Test void pngCoverFromCatalogueAndSafeFallback(){
    String url="https://cdn.mangaupdates.com/image/thumb/i501230.png";
    assertTrue(Covers.allowed(url.replace("thumb/","")));
    assertFalse(Covers.allowed(url+"?other=1"));
    assertFalse(Covers.allowed(url.replace("/thumb/","/../")));
    assertFalse(Covers.allowed(url.replace(".png",".svg")));
    var c=ReleaseClient.comic(new ObjectMapper().readTree("""
      {"series_id":42,"title":"Garden","image":{"url":{"original":"https://untrusted.invalid/a.png","thumb":"%s"}}}
      """.formatted(url)));
    assertEquals(url,c.cover());
    assertEquals("image/png",Covers.format(java.util.HexFormat.of().parseHex("89504e470d0a1a0a")).toString());
    assertNull(Covers.format("<svg/>".getBytes()));
  }
  @Test void searchAndPoster() throws Exception {
    var rows=new java.util.ArrayList<java.util.Map<String,Object>>();
    rows.add(java.util.Map.of("title","Mushoku Tensei"));
    rows.add(java.util.Map.of("title","Mushoku"));
    com.mangavault.common.TitleSearch.discover(rows,"mushoku");
    assertEquals(2,rows.size());
    assertEquals("Mushoku",rows.getFirst().get("title"));
    com.mangavault.common.TitleSearch.narrow(rows,"mushoku");
    assertEquals(1,rows.size());
    String cover="https://media.kitsu.app/manga/poster_images/12/medium.jpg";
    assertTrue(Covers.allowed(cover));
    String current="https://media.kitsu.app/manga/54139/poster_image/medium-9491633b3d19666dba2e36e07413389e.jpeg";
    assertTrue(Covers.allowed(current));
    assertFalse(Covers.allowed(current+"?next=bad"));
    assertFalse(Covers.allowed(current.replace("54139","..")));
    assertFalse(Covers.allowed(cover+"?next=bad"));
    assertFalse(Covers.allowed(cover.replace(".app/",".app.other/")));
    var sample=Kitsu.parse(new ObjectMapper().readTree("""
      {"type":"manga","id":"12","attributes":{"canonicalTitle":"Garden","subtype":"manga",
      "posterImage":{"medium":"https://media.kitsu.app/manga/poster_images/12/medium.jpg"},
      "description":"A <b>garden</b>","averageRating":"87.12","status":"finished"}}
      """));
    assertEquals(cover,sample.cover());
    assertEquals("A garden",sample.summary());
    assertEquals("completed",sample.publication());
    assertEquals(87.12,sample.community().doubleValue());
  }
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
