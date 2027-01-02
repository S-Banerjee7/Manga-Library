package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import com.mangavault.metadata.ReleaseClient.Release;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Component;

/** Public series metadata only. The feed key fits the existing 65-character columns. */
@Component
class SeriesPages {
  record Series(Map<String, Object> details, List<Release> releases) {}
  record Target(String kind, String endpoint) {
    String key() {
      try {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(endpoint.getBytes(StandardCharsets.UTF_8));
        return kind + ":" + HexFormat.of().formatHex(hash, 0, 30);
      } catch (java.security.NoSuchAlgorithmException ex) {
        throw new IllegalStateException(ex);
      }
    }
  }

  static Target target(URI uri) {
    String host = uri.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
    String path = uri.getRawPath();
    if (host.equals("madnovels.com") && path.matches("/novel/[a-zA-Z0-9_-]{1,420}/?"))
      return new Target("mad", "https://madnovels.com/rss/novel/" +
          path.substring(7).replaceFirst("/$", "") + ".xml");
    if (host.equals("novelupdates.com") && path.matches("/series/[A-Za-z0-9_-]{1,420}/?"))
      return new Target("nu", "https://www.novelupdates.com" + path.replaceFirst("/?$", "/"));
    if ((host.equals("webtoons.com") || host.equals("m.webtoons.com") || host.equals("us.webtoons.com"))
        && path.matches("/[a-z]{2}(?:-[a-z]{2})?/[A-Za-z0-9_-]+/[A-Za-z0-9_-]+/(list|rss)/?")) {
      var id = TITLE.matcher(Objects.toString(uri.getRawQuery(), ""));
      if (id.find())
        return new Target("wt", "https://www.webtoons.com" + path.replaceFirst("(list|rss)/?$", "rss")
            + "?title_no=" + id.group(1));
    }
    return null;
  }

  static boolean supports(String key) {
    return key != null && (key.startsWith("nu:") || key.startsWith("wt:") || key.startsWith("mad:"));
  }

  private static final Pattern TITLE = Pattern.compile("(?:^|&)title_no=([0-9]{1,12})(?:&|$)");
  private static final Pattern EPISODE = Pattern.compile("(?i)\\b(?:ep(?:isode)?|ch(?:apter)?)\\.?\\s*#?\\s*([0-9]+(?:\\.[0-9]+)?[a-z]?)\\b");
  private static final Pattern NUMBER = Pattern.compile("[?&]episode_no=([0-9]+)");
  private final MetadataProvider provider;
  private final Cache<String, Series> cache =
      Caffeine.newBuilder().maximumSize(80).expireAfterWrite(Duration.ofMinutes(5)).build();
  private long next;
  SeriesPages(MetadataProvider provider) { this.provider = provider; }

  Series read(String input) {
    if (!provider.enabled()) throw new IllegalArgumentException("Online search is turned off. You can still enter details by hand.");
    Target t = target(URI.create(ReleaseClient.url(input)));
    if (t == null) throw new IllegalArgumentException("Paste a series link from one of the sites listed here.");
    MangaBaka.requireSource(t.kind());
    return cache.get(t.key(), unused -> fetch(t));
  }

  ReleaseClient.Page page(String input, int page) {
    Target t = target(URI.create(ReleaseClient.url(input)));
    if (t == null || !provider.enabled()) throw new IllegalArgumentException("Source unavailable.");
    MangaBaka.requireSource(t.kind());
    if (t.kind().equals("wt") && t.endpoint().contains("/en/")) {
      try {
        return archive(t, page);
      } catch (java.io.IOException | RuntimeException unavailable) {
        if (page>1) throw new IllegalArgumentException("Older episodes unavailable.");
      }
    }
    return new ReleaseClient.Page(read(input).releases(),false);
  }

  // The discovery feed has an RSS fallback. Corrections need the actual paginated listing.
  ReleaseClient.Page evidencePage(String input,int page){
    Target t=target(URI.create(ReleaseClient.url(input)));
    if(t==null||!t.kind().equals("wt")||!t.endpoint().contains("/en/")||!provider.enabled())
      throw new IllegalArgumentException("No English episode list.");
    MangaBaka.requireSource("wt");
    try{return archive(t,page,true);}
    catch(java.io.IOException ex){throw new IllegalArgumentException("Episode list unavailable.");}
  }

  private ReleaseClient.Page archive(Target t,int page) throws java.io.IOException {
    return archive(t,page,false);
  }

  private synchronized ReleaseClient.Page archive(Target t, int page,boolean evidence) throws java.io.IOException {
    String url = t.endpoint().replace("/rss?", "/list?")+"&page="+page;
    long wait = next - System.currentTimeMillis();
    try {
      if (wait>0) Thread.sleep(wait);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException();
    }
    next = System.currentTimeMillis()+2500;
    return listing(download(url,true), t.endpoint().split("title_no=")[1], page,evidence);
  }

  static ReleaseClient.Page listing(Document doc, String series, int page) {
    return listing(doc,series,page,false);
  }

  static ReleaseClient.Page listing(Document doc,String series,int page,boolean evidence) {
    var rows = new ArrayList<Release>();
    for (var a : doc.select("li a[href*='/viewer']")) {
      String url = reader(a.absUrl("href"),true);
      if (url == null) continue;
      var id = TITLE.matcher(URI.create(url).getRawQuery());
      if (!id.find() || !series.equals(id.group(1))) continue;
      var title = a.select(".subj, .episode_title").text().strip();
      if (title.isEmpty()) title = a.text().strip();
      var number = NUMBER.matcher(url);
      var ep = EPISODE.matcher(title);
      var index = a.select(".tx, .episode_no").text().replaceFirst("^#","").strip();
      // Season-local numbers restart. Prefer the visible series index in that case.
      String label = ep.find() && !title.toLowerCase(Locale.ROOT).contains("season") ? ep.group(1)
          : index.matches("[0-9]{1,10}") ? index : number.find() ? number.group(1) : "";
      if (!label.isEmpty()) rows.add(new Release(label, a.select(".date").text(),title,url));
    }
    if (rows.isEmpty()) throw new IllegalArgumentException("No public episode list.");
    boolean more = page < 1000 && doc.select("a[href*='page=']").stream()
        .anyMatch(a -> a.attr("href").matches(".*[?&]page="+(page+1)+"(?:&.*)?$"));
    return new ReleaseClient.Page(evidence?List.copyOf(rows):Releases.sorted(rows), more);
  }

  private synchronized Series fetch(Target t) {
    try {
      long wait = next - System.currentTimeMillis();
      if (wait > 0) Thread.sleep(wait);
      next = System.currentTimeMillis() + 2500;
      boolean novel = t.kind().equals("nu");
      if (t.kind().equals("mad")) {
        try {
          return mad(download(t.endpoint(), false));
        } catch (java.io.IOException | RuntimeException unavailable) {
          // The RSS endpoint is generated only from a validated public series slug.
          String page = t.endpoint().replace("/rss/novel/", "/novel/");
          return madPage(download(page.substring(0, page.length()-4), true));
        }
      }
      Document doc = download(t.endpoint(), novel);
      return novel ? novel(doc) : webtoon(doc);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException();
    } catch (Exception ex) {
      if (t.kind().equals("nu"))
        throw new IllegalArgumentException("NovelUpdates did not return a readable series page. Try the alternate novel source or paste the public listing below.");
      throw new IllegalArgumentException("We couldn’t find chapters for this series. Check the link or paste the chapter list.");
    }
  }

  private Document download(String url, boolean html) throws java.io.IOException {
    MangaBaka.recordFetch(URI.create(url).getHost());
    return Jsoup.connect(url)
        .userAgent(com.mangavault.common.Brand.NAME+"/0.7 (personal reading tracker)")
        .timeout(8500).followRedirects(false).maxBodySize(1500000)
        .ignoreContentType(true).parser(html ? Parser.htmlParser() : Parser.xmlParser()).get();
  }

  // Keep only public reader links from the selected provider, never a guessed chapter number.
  static String reader(String value, boolean webtoon) {
    try {
      URI u = URI.create(value.strip());
      if (!"https".equals(u.getScheme()) || u.getHost()==null || u.getPort()!=-1 ||
          u.getUserInfo()!=null || value.length()>1800) return null;
      if (webtoon) {
        if (!Set.of("webtoons.com","www.webtoons.com","m.webtoons.com","us.webtoons.com").contains(u.getHost())
            || !u.getRawPath().matches("/en/[A-Za-z0-9_/-]+/viewer/?")
            || !TITLE.matcher(Objects.toString(u.getRawQuery(),"")).find()
            || !NUMBER.matcher(u.toString()).find()) return null;
      } else if (!Set.of("madnovels.com","www.madnovels.com").contains(u.getHost())
          || !u.getRawPath().matches("/novel/[a-zA-Z0-9_-]+/chapter/[a-zA-Z0-9_.-]+/?")) return null;
      return u.toASCIIString();
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  static Series madPage(Document doc) {
    String title = doc.select("h1").stream().map(Element::text).filter(t -> !t.isBlank())
        .findFirst().orElse("");
    String summary = doc.select("meta[property=og:description],meta[name=description]").attr("content");
    var data = details(title, summary);
    var chapters = new ArrayList<Release>();
    for (var link : doc.select("a[href]")) {
      String raw = link.text();
      var chapter = EPISODE.matcher(raw);
      if (chapter.lookingAt()) chapters.add(new Release(chapter.group(1), "", raw, reader(link.absUrl("href"), false)));
    }
    if (chapters.isEmpty()) throw new IllegalArgumentException("No visible releases.");
    return new Series(data, Releases.sorted(chapters));
  }

  static Series novel(Document doc) {
    var labels = Taxonomy.from(String.join(", ", doc.select("#seriesgenre a").eachText()),
        String.join(", ", doc.select("#showtags a").stream().limit(60).map(Element::text).toList()));
    String title = doc.select(".seriestitlenu, h1.entry-title").text();
    if (title.isBlank()) title = doc.select("meta[property=og:title]").attr("content").replaceFirst(" - Novel Updates$", "");
    String summary = doc.select("#editdescription").text();
    if (summary.isBlank()) summary = doc.select("meta[property=og:description]").attr("content");
    var details = details(title, summary);
    String status = doc.select("#editstatus").text().toLowerCase(Locale.ROOT);
    if (status.contains("ongoing")) details.put("publication","releasing");
    else if (status.contains("completed")) details.put("publication","completed");
    details.put("genre", labels.genre());
    details.put("tags", labels.tags());
    var image = doc.select(".seriesimg img").attr("src");
    if (Covers.allowed(image)) details.put("externalCover", image);
    var releases = new ArrayList<Release>();
    for (Element row : doc.select("#myTable tr, table.tablesorter tr, #myTable1 tr")) {
      var cells = row.select("td");
      if (cells.size() < 3) continue;
      String raw = row.select(".chp-release").text().strip();
      if (raw.isBlank()) raw = cells.get(2).text().strip();
      // Keep volume-qualified and special labels intact. Never invent a global chapter number.
      String label = raw.replaceFirst("(?i)^(?:c|ch\\.?|chapter)\\s*(?=[0-9])", "");
      if (!label.isBlank() && label.length() <= 100)
        releases.add(new Release(label, cells.first().text(), cells.get(1).text()));
    }
    return new Series(details, releases);
  }

  static Series mad(Document doc) {
    var channel = doc.selectFirst("channel");
    if (channel == null) throw new IllegalArgumentException("We couldn’t find the novel’s chapter list.");
    var title = channel.selectFirst("title").text().replaceFirst("(?i)\\s*[-|–—]\\s*MADNovels.*$", "");
    var data = details(title, Jsoup.parse(channel.select("channel > description").text()).text());
    var chapters = new ArrayList<Release>();
    for (Element item : channel.select("item")) {
      String raw = item.select("title").text();
      var chapter = EPISODE.matcher(raw);
      if (chapter.find()) chapters.add(new Release(chapter.group(1), "", raw, reader(item.select("link").text(), false)));
    }
    if (chapters.isEmpty()) throw new IllegalArgumentException("Missing chapter labels.");
    return new Series(data, chapters);
  }

  static Series webtoon(Document doc) {
    var channel = doc.selectFirst("channel");
    if (channel == null) throw new IllegalArgumentException("No RSS channel.");
    var details = details(channel.selectFirst("title").text(),
        Jsoup.parse(channel.select("channel > description").text()).text());
    var releases = new ArrayList<Release>();
    for (Element item : channel.select("item")) {
      String title = item.select("title").text();
      var ep = EPISODE.matcher(title);
      var number = NUMBER.matcher(item.select("link").text());
      String label = ep.find() ? ep.group(1) : number.find() ? number.group(1) : "";
      String date = "";
      try {
        date = ZonedDateTime.parse(item.select("pubDate").text(), DateTimeFormatter.RFC_1123_DATE_TIME)
            .toLocalDate().toString();
      } catch (DateTimeException ignored) { }
      if (!label.isEmpty() && label.length() <= 100)
        releases.add(new Release(label, date, title, reader(item.select("link").text(), true)));
    }
    return new Series(details, releases);
  }

  private static Map<String,Object> details(String title, String summary) {
    if (title.isBlank() || title.length() > 500) throw new IllegalArgumentException("Missing title.");
    var result = new HashMap<String,Object>();
    result.put("title", title);
    if (!summary.isBlank()) result.put("summary", summary.substring(0, Math.min(14000, summary.length())));
    return result;
  }
}
