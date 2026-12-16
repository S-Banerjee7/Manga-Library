package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ReleaseTest {
  @Test
  void exactReadersOnly() {
    String id = "a02a1192-5569-4567-8901-000000000009";
    assertEquals("https://mangadex.org/chapter/"+id, ReleaseClient.dexReader(id,"en"));
    assertNull(ReleaseClient.dexReader(id,"fr"));
    assertNull(ReleaseClient.dexReader("50","en"));
    assertNull(SeriesPages.reader("https://other.example/novel/sample/chapter/1",false));
    assertNull(SeriesPages.reader("https://www.webtoons.com/en/fantasy/story/list?title_no=123",true));
    var old = new ReleaseClient.Release("50","","");
    var fresh = new ReleaseClient.Release("50","","",ReleaseClient.dexReader(id,"en"));
    assertEquals(List.of(fresh),Releases.sorted(List.of(old,fresh)));
  }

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

  @Test
  void novelAndWebtoonSeries() {
    String novel = "https://www.novelupdates.com/series/" + "long-title-".repeat(14);
    String web = "https://www.webtoons.com/en/fantasy/spring/list?title_no=123";
    assertTrue(ReleaseClient.identify(novel).startsWith("nu:"));
    assertTrue(ReleaseClient.identify(novel).length() <= 65);
    assertEquals(ReleaseClient.identify(novel), ReleaseClient.identify(novel + "/?pg=2"));
    assertTrue(ReleaseClient.identify(web).startsWith("wt:"));
    assertEquals(ReleaseClient.identify(web), ReleaseClient.identify(web.replace("/list", "/rss")));
    assertEquals("custom", ReleaseClient.identify(web.replace("title_no", "page")));
    var n = SeriesPages.novel(org.jsoup.Jsoup.parse("""
        <h1 class="seriestitlenu">An Autumn Leaf</h1><div id="editdescription">A story.</div>
        <div id="seriesgenre"><a>Fantasy</a></div><div id="showtags"><a>Magic</a></div>
        <table id="myTable"><tbody>
        <tr><td>12/16/26</td><td>Group</td><td><span>c45.10</span></td></tr>
        <tr><td>12/14/26</td><td>Group</td><td>v2c4</td></tr></tbody></table>
        """));
    assertEquals("An Autumn Leaf", n.details().get("title"));
    assertEquals("Magic", n.details().get("tags"));
    assertEquals("45.10", n.releases().getFirst().label());
    assertEquals("v2c4", n.releases().getLast().label());
    var w = SeriesPages.webtoon(org.jsoup.Jsoup.parse("""
        <rss><channel><title>Spring</title><description>Test</description>
        <item><title>Ep. 50 - Sunset</title><link>https://www.webtoons.com/en/fantasy/spring/episode-50/viewer?title_no=123&amp;episode_no=51</link></item>
        <item><title>Forest</title><link>https://www.webtoons.com/?episode_no=49</link></item>
        </channel></rss>
        """, "", org.jsoup.parser.Parser.xmlParser()));
    assertEquals("Spring", w.details().get("title"));
    assertEquals("50", w.releases().getFirst().label());
    assertTrue(w.releases().getFirst().readerUrl().endsWith("episode_no=51"));
    assertNull(w.releases().getLast().readerUrl());
    assertEquals("49", w.releases().getLast().label());
  }
  @Test
  void translatedNovelFeed() {
    String link = "https://madnovels.com/novel/fabre-in-sacheons-tang/";
    assertEquals("https://madnovels.com/rss/novel/fabre-in-sacheons-tang.xml",
        SeriesPages.target(java.net.URI.create(link)).endpoint());
    var feed = SeriesPages.mad(org.jsoup.Jsoup.parse("""
      <rss><channel><title>Spring - MADNovels</title><description>Description</description>
      <item><title>Chapter 35.10: Summer</title><link>https://madnovels.com/novel/spring/chapter/35.10</link></item>
      <item><title>Announcement</title></item></channel></rss>
      """, "", org.jsoup.parser.Parser.xmlParser()));
    assertEquals("Spring",feed.details().get("title"));
    assertEquals(1,feed.releases().size());
    assertEquals("35.10",feed.releases().getFirst().label());
    assertEquals("https://madnovels.com/novel/spring/chapter/35.10",feed.releases().getFirst().readerUrl());
  }
  @Test
  void publicNovelPageIncludesLatestOutsideFirstPage() {
    var result = SeriesPages.madPage(org.jsoup.Jsoup.parse("""
      <meta property="og:description" content="A story."><h1>Spring</h1>
      <a href="/one">Chapter 1</a><a href="/two">Chapter 2</a>
      <a href="/latest">Chapter 350: Summer</a><a href="/info">About chapter 400</a>
      """));
    assertEquals("A story.",result.details().get("summary"));
    assertEquals("350",result.releases().getFirst().label());
    assertEquals(3,result.releases().size());
  }
}
