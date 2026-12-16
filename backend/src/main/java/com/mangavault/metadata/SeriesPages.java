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
    return key != null && (key.startsWith("nu:") || key.startsWith("wt:"));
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
    if (!provider.enabled()) throw new IllegalArgumentException("External lookups are disabled.");
    Target t = target(URI.create(ReleaseClient.url(input)));
    if (t == null) throw new IllegalArgumentException("Choose a supported series URL.");
    return cache.get(t.key(), unused -> fetch(t));
  }

  private synchronized Series fetch(Target t) {
    try {
      long wait = next - System.currentTimeMillis();
      if (wait > 0) Thread.sleep(wait);
      next = System.currentTimeMillis() + 2500;
      boolean novel = t.kind().equals("nu");
      Document doc = Jsoup.connect(t.endpoint())
          .userAgent("MangaVault/0.7 (personal reading tracker)")
          .timeout(10000).followRedirects(false).maxBodySize(1500000)
          .parser(novel ? Parser.htmlParser() : Parser.xmlParser()).get();
      return novel ? novel(doc) : webtoon(doc);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException();
    } catch (Exception ex) {
      throw new IllegalArgumentException("Could not load this series. Check the link or save it with manual chapters.");
    }
  }

  static Series novel(Document doc) {
    var labels = Taxonomy.from(String.join(", ", doc.select("#seriesgenre a").eachText()),
        String.join(", ", doc.select("#showtags a").stream().limit(60).map(Element::text).toList()));
    var details = details(doc.select(".seriestitlenu").text(), doc.select("#editdescription").text());
    details.put("genre", labels.genre());
    details.put("tags", labels.tags());
    var image = doc.select(".seriesimg img").attr("src");
    if (Covers.allowed(image)) details.put("externalCover", image);
    var releases = new ArrayList<Release>();
    for (Element row : doc.select("#myTable tbody tr, table.tablesorter tbody tr")) {
      var cells = row.select("td");
      if (cells.size() < 3) continue;
      String raw = cells.last().text().strip();
      // Keep volume-qualified and special labels intact. Never invent a global chapter number.
      String label = raw.replaceFirst("(?i)^(?:c|ch\\.?|chapter)\\s*(?=[0-9])", "");
      if (!label.isBlank() && label.length() <= 100)
        releases.add(new Release(label, cells.first().text(), cells.get(1).text()));
    }
    return new Series(details, releases);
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
        releases.add(new Release(label, date, title));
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
