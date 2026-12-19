package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ReleaseTest {
  @Test void weeklyChartsKeepProviderOrderAndRejectArbitrarySources()throws Exception{
    var json=new tools.jackson.databind.ObjectMapper();
    String series="""
        {"id":1,"state":"active","type":"manga","content_rating":"safe",
        "titles":[{"language":"ja","title":"A"},{"language":"en","title":"Garden","is_primary":true}],
        "tags":[{"name":"Adventure","is_genre":true}],"published":{"start_date":"2018-04-09"},
        "source":{"manga_updates":{"id":"a"}}}
        """;
    var a=MangaBaka.risingComic(json.readTree(series));
    var b=MangaBaka.risingComic(json.readTree(series.replace("\"id\":1","\"id\":2").replace("\"id\":\"a\"","\"id\":\"b\"")));
    assertEquals("Garden",a.title());
    assertEquals(2018,a.year().intValue());
    assertNull(MangaBaka.risingComic(json.readTree(series.replace("safe","pornographic"))));
    assertEquals(List.of(a,b),GlobalCharts.combine(List.of(List.of(a),List.of(b,a))));
    assertFalse(GlobalCharts.valid(List.of("mb","mb")));
    assertFalse(GlobalCharts.valid(List.of("https://example.org")));
    assertTrue(GlobalCharts.valid(List.of("mu","mb")));
  }

  @Test
  void webtoonArchiveRespectsSeriesAndRealViewerIds() {
    var page = SeriesPages.listing(org.jsoup.Jsoup.parse("""
        <ul><li><a href="/en/fantasy/test/episode/viewer?episode_no=51&amp;title_no=123">
        <span class="subj">Ep. 50</span></a></li>
        <li><a href="/en/fantasy/test/season/viewer?episode_no=56&amp;title_no=123">
        <span class="subj">[Season 2] Ep. 1</span><span class="tx">#55</span></a></li>
        <li><a href="/en/fantasy/other/episode/viewer?episode_no=50&amp;title_no=999">Ep. 49</a></li></ul>
        <a href="?title_no=123&amp;page=2">2</a>
        ""","https://www.webtoons.com"),"123",1);
    assertTrue(page.more());
    assertEquals(2,page.items().size());
    assertEquals("55",page.items().getFirst().label());
    assertEquals("50",page.items().getLast().label());
    assertTrue(page.items().getLast().readerUrl().contains("episode_no=51"));
  }

  @Test
  void englishReaderRequiresOneMatchingEdition() {
    String id = "f02a1192-5569-4567-8901-000000000009";
    var mapper = new tools.jackson.databind.ObjectMapper();
    String row = """
        {"id":"%s","attributes":{"originalLanguage":"ko","title":{"en":"Test Series"},
        "links":{"mu":"123abc"}}}
        """.formatted(id);
    var one = mapper.readTree("{\"data\":[" + row + "]}");
    assertEquals(id, ChapterReaders.choose(one,"123abc","Renamed","Manhwa").orElseThrow());
    assertTrue(ChapterReaders.choose(one,"123abc","Test Series","Novel").isEmpty());
    assertTrue(ChapterReaders.choose(one,"123abc","Test Series","Manga").isEmpty());
    assertTrue(ChapterReaders.choose(one,"another","Test Series","Manhwa").isEmpty());
    var two = mapper.readTree("{\"data\":[" + row + "," + row.replace("f02a","b022") + "]}");
    assertTrue(ChapterReaders.choose(two,"","Test Series","manhwa").isEmpty());
    assertEquals(id,ChapterReaders.choose(one,"","Test-Series","manhwa").orElseThrow());
  }

  @Test
  void privatePatternsPreserveExactLabelsAndProviderLinks() {
    var template = ChapterReaders.pattern("https://example.org/book/chapter-{chapter}");
    var rows = List.of(new ReleaseClient.Release("50","",""),
        new ReleaseClient.Release("50.10","",""),
        new ReleaseClient.Release("3-5","",""),
        new ReleaseClient.Release("7","","","https://example.org/official/7"));
    var linked = ChapterReaders.apply(rows,template);
    assertEquals("https://example.org/book/chapter-50",linked.get(0).readerUrl());
    assertTrue(linked.get(1).readerUrl().endsWith("50.10"));
    assertNull(linked.get(2).readerUrl());
    assertEquals(rows.get(3),linked.get(3));
    assertNull(rows.get(0).readerUrl());
    assertThrows(IllegalArgumentException.class,()->ChapterReaders.pattern("http://example.org/{chapter}"));
    assertThrows(IllegalArgumentException.class,()->ChapterReaders.pattern("https://{chapter}.example.org/title"));
    assertThrows(IllegalArgumentException.class,()->ChapterReaders.pattern("https://example.org/series"));
  }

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
