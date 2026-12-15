package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ReleaseTest {
  @Test
  void identity() {
    assertEquals("mb:123", ReleaseClient.identify("https://mangabaka.org/manhwa/123/Test"));
    assertEquals("mu:9bb", ReleaseClient.identify("https://www.mangaupdates.com/series/9bb/title"));
    assertEquals("custom", ReleaseClient.identify("https://example.org/series/123"));
    assertThrows(IllegalArgumentException.class, () -> ReleaseClient.identify("file:///invalid"));
  }

  @Test
  void genres() {
    var t = Taxonomy.from("Fantasy, action, Adventure", "Magic, Fantasy, Magic");
    assertEquals("Action", t.genre());
    assertEquals("Fantasy, Adventure, Magic", t.tags());
  }

  @Test
  void preserveRawLabels() {
    var a = new ReleaseClient.Release("31.10", "", "");
    var b = new ReleaseClient.Release("32-34", "", "");
    var c = new ReleaseClient.Release("Prologue", "", "");
    assertEquals(List.of(b, a, c), Releases.sorted(List.of(c, a, b, a)));
  }
}
