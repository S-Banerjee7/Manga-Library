package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ReleaseTest {
  @Test
  void partsAndRanges() {
    var labels = List.of("2", "42b-c", "41c", "25", "42e", "42a", "42d", "41d", "40.1", "Extra");
    var result =
        Releases.sorted(labels.stream().map(x -> new ReleaseClient.Release(x, "", "")).toList());
    assertEquals(
        List.of("42e", "42d", "42b-c", "42a", "41d", "41c", "40.1", "25", "2", "Extra"),
        result.stream().map(ReleaseClient.Release::label).toList());
    assertEquals("42c", Releases.position("42b-c").display());
    assertEquals("397", Releases.position("396–397").display());
    assertFalse(Releases.ahead("40.1", "42e"));
    assertTrue(Releases.ahead("42d", "42b-c"));
  }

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
