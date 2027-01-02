package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import java.net.URI;
import java.time.*;
import java.util.*;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@Component
public class ReleaseClient {
  static final String MU = "https://api.mangaupdates.com/v1/";
  static final String DEX = "https://api.mangadex.org/manga/";
  private final RestClient client;
  private final MetadataProvider provider;
  private long after;
  private final Cache<String, Map<String, Object>> titles =
      Caffeine.newBuilder().expireAfterWrite(Duration.ofHours(6)).maximumSize(200).build();

  ReleaseClient(MetadataProvider provider) {
    this.provider = provider;
    var f = new SimpleClientHttpRequestFactory();
    f.setConnectTimeout(5500);
    f.setReadTimeout(14000);
    client =
        RestClient.builder()
            .requestFactory(f)
            .defaultHeader("User-Agent", com.mangavault.common.Brand.NAME+"/0.5 (personal chapter tracker)")
            .build();
  }

  // Arbitrary sites are bookmarks. Only fixed API endpoints receive remote requests.
  public static String url(String input) {
    if (input == null || input.isBlank()) return null;
    var value = input.strip();
    try {
      URI u = URI.create(value);
      if ("https".equalsIgnoreCase(u.getScheme())
          && u.getHost() != null
          && u.getUserInfo() == null
          && u.getPort() == -1
          && value.length() <= 1400) return value;
    } catch (RuntimeException ignored) {
    }
    throw new IllegalArgumentException("Paste the full series link, starting with https://.");
  }

  public static String identify(String input) {
    if (url(input) == null) return null;
    URI uri = URI.create(input.strip());
    var host = uri.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
    var target = SeriesPages.target(uri);
    if (target != null) return target.key();
    String[] p = uri.getPath().split("/");
    if (p.length >= 3) {
      if (host.equals("mangaupdates.com")
          && p[1].equals("series")
          && p[2].matches("[a-zA-Z0-9]{1,12}")) return "mu:" + p[2].toLowerCase(Locale.ROOT);
      if (host.equals("mangadex.org")
          && p[1].equals("title")
          && p[2].matches("(?i)[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))
        return "dex:" + p[2].toLowerCase(Locale.ROOT);
      if (host.equals("mangabaka.org")
          && p[1].matches("series|manga|manhwa|manhua|novel|other|oel")
          && p[2].matches("[0-9]{1,12}")) return "mb:" + p[2];
    }
    return "custom";
  }

  public static String link(String key) {
    if (key == null) return null;
    if (key.startsWith("mu:")) return "https://www.mangaupdates.com/series/" + key.substring(3);
    if (key.startsWith("dex:")) return "https://mangadex.org/title/" + key.substring(4);
    return null;
  }

  private synchronized JsonNode fetch(String url, Object body) {
    MangaBaka.requireSource(url.startsWith(MU)?"MU":"DEX");
    if (!provider.enabled()) throw new IllegalArgumentException("Online search is turned off. You can still enter details by hand.");
    try {
      long wait = after - System.currentTimeMillis();
      if (wait > 0) Thread.sleep(wait);
      after = System.currentTimeMillis() + 1800;
      MangaBaka.recordFetch(url.startsWith(MU)?"MangaUpdates":"MangaDex");
      return body == null
          ? client.get().uri(URI.create(url)).retrieve().body(JsonNode.class)
          : client
              .post()
              .uri(URI.create(url))
              .contentType(MediaType.APPLICATION_JSON)
              .body(body)
              .retrieve()
              .body(JsonNode.class);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException();
    } catch (RuntimeException e) {
      throw new IllegalArgumentException(
          "Provider unavailable. Check the series link or try later.");
    }
  }

  // Negative IDs are local keys for MangaUpdates-only records. The public ID is base 36.
  static MetadataProvider.Comic comic(JsonNode n) {
    long id = n.path("series_id").asLong(0);
    String name = n.path("title").asString("").strip();
    String format = n.path("type").asString("").toLowerCase(Locale.ROOT);
    var images=n.path("image").path("url");
    String image=images.path("original").asString("");
    if(!Covers.allowed(image))image=images.path("thumb").asString("");
    String mu = Long.toString(id, 36);
    List<String> genres = new ArrayList<>(), tags = new ArrayList<>();
    for (var g : n.path("genres")) genres.add(g.path("genre").asString(""));
    for (var t : n.path("categories"))
      if (tags.size() < 60 && t.path("votes").asInt(0) > 0)
        tags.add(t.path("category").asString(""));
    if (id < 1
        || id > 9007199254740991L
        || name.isEmpty()
        || name.length() > 500
        || genres.stream().anyMatch(g -> g.equalsIgnoreCase("Hentai"))) return null;
    var labels = Taxonomy.from(String.join(", ", genres), String.join(", ", tags));
    String description =
        n.path("description")
            .asString("")
            .replaceAll("<[^>]{1,500}>", "")
            .replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1");
    String state = n.path("completed").asBoolean(false) ? "completed" : null;
    int year = n.path("year").asInt(0);
    return new MetadataProvider.Comic(
        -id,
        name,
        "",
        format,
        labels.genre(),
        labels.tags(),
        "",
        "",
        description,
        Covers.allowed(image) ? image : "",
        link("mu:" + mu),
        year > 0 ? year : null,
        state,
        n.path("bayesian_rating").isNumber() ? n.path("bayesian_rating").asDouble() * 10 : null,
        null,
        mu);
  }

  private final Cache<String,List<MetadataProvider.Comic>> searches = Caffeine.newBuilder()
      .maximumSize(100).expireAfterWrite(Duration.ofMinutes(30)).build();
  List<MetadataProvider.Comic> find(String q){
    MangaBaka.requireSource("MU");
    return searches.get(q,key->{
      var out=new ArrayList<MetadataProvider.Comic>();
      for(var result:fetch(MU+"series/search",Map.of("search",key,"page",1,"perpage",15)).path("results")){
        var item=comic(result.path("record"));
        if(item!=null&&Set.of("manga","manhua","manhwa","novel","oel").contains(item.format()))out.add(item);
      }
      return List.copyOf(out);
    });
  }

  MetadataProvider.BrowsePage browse(String format, int page, String query) {
    return browse(format,page,query,"rating");
  }

  MetadataProvider.BrowsePage browse(String format,int page,String query,String order) {
    String type = Character.toUpperCase(format.charAt(0)) + format.substring(1);
    var args = new HashMap<String, Object>();
    args.put("type", List.of(type));
    args.put("page", page);
    args.put("perpage", 25);
    if (!query.isBlank()) args.put("search", query);
    else args.put("orderby", order);
    var results = fetch(MU + "series/search", args).path("results");
    if (!results.isArray()) throw new IllegalArgumentException("Unavailable catalogue");
    var out = new ArrayList<MetadataProvider.Comic>();
    for (var row : results) {
      var c = comic(row.path("record"));
      if (c != null && format.equals(c.format())) out.add(c);
    }
    return new MetadataProvider.BrowsePage(List.copyOf(out), results.size() >= 25);
  }

  MetadataProvider.Comic refresh(long id) {
    var result = comic(fetch(MU + "series/" + Math.negateExact(id), null));
    if (result == null || result.id() != id)
      throw new IllegalArgumentException("Series unavailable");
    return result;
  }

  String dexRating(String id){
    var score=fetch("https://api.mangadex.org/statistics/manga/"+id,null)
      .path("statistics").path(id).path("rating").path("average");
    return score.isNumber()?String.format(Locale.ROOT,"%.1f/10",score.asDouble()):"Unavailable";
  }

  JsonNode searchDex(String encoded) {
    return fetch("https://api.mangadex.org/manga?limit=20&title="+encoded,null);
  }

  public Map<String, Object> metadata(String key) {
    return titles.get(
        key,
        k -> {
          var m = new HashMap<String, Object>();
          List<String> genres = new ArrayList<>(), tags = new ArrayList<>();
          if (k.startsWith("mu:")) {
            var n = fetch(MU + "series/" + Long.parseLong(k.substring(3), 36), null);
            m.put("format", n.path("type").asString(""));
            m.put("title", n.path("title").asString(""));
            m.put("summary", n.path("description").asString(""));
            m.put("externalCover", n.path("image").path("url").path("original").asString(""));
            for (var g : n.path("genres")) genres.add(g.path("genre").asString(""));
            for (var t : n.path("categories"))
              if (tags.size() < 65 && t.path("votes").asInt(0) > 0)
                tags.add(t.path("category").asString(""));
            if (n.path("completed").asBoolean(false)) m.put("publication", "completed");
          } else if (k.startsWith("dex:")) {
            var n = fetch(DEX + k.substring(4) + "?includes%5B%5D=cover_art", null).path("data");
            var a = n.path("attributes");
            m.put(
                "title",
                a.path("title")
                    .path("en")
                    .asString(
                        a.path("title").propertyNames().stream()
                            .findFirst()
                            .map(z -> a.path("title").path(z).asString(""))
                            .orElse("")));
            m.put("summary", a.path("description").path("en").asString(""));
            m.put("publication", a.path("status").asString("").replace("ongoing", "releasing"));
            for (var g : a.path("tags")) {
              var attr = g.path("attributes");
              (attr.path("group").asString("").equals("genre") ? genres : tags)
                  .add(attr.path("name").path("en").asString(""));
            }
            for (var r : n.path("relationships"))
              if (r.path("type").asString("").equals("cover_art"))
                m.put(
                    "externalCover",
                    "https://uploads.mangadex.org/covers/"
                        + k.substring(4)
                        + "/"
                        + r.path("attributes").path("fileName").asString("")
                        + ".256.jpg");
          } else throw new IllegalArgumentException("Choose a supported series link.");
          var t = Taxonomy.from(String.join(", ", genres), String.join(", ", tags));
          m.put("genre", t.genre());
          m.put("tags", t.tags());
          return m;
        });
  }

  public record Release(String label, String date, String title, String readerUrl) {
    Release(String label, String date, String title) { this(label, date, title, null); }
  }

  public static String dexReader(String id, String language) {
    if (!"en".equals(language) || !id.matches("(?i)[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))
      return null;
    return "https://mangadex.org/chapter/" + id;
  }

  record Page(List<Release> items, boolean more) {}

  Page page(String key, int page) {return page(key,page,false);}

  Page page(String key,int page,boolean evidence) {
    int size = 100;
    boolean mu = key.startsWith("mu:");
    JsonNode data =
        mu
            ? fetch(
                MU + "releases/search",
                Map.of(
                    "search_type",
                    "series",
                    "search",
                    String.valueOf(Long.parseLong(key.substring(3), 36)),
                    "perpage",
                    size,
                    "page",
                    page))
            : fetch(
                DEX
                    + key.substring(4)
                    + "/feed?translatedLanguage%5B%5D=en&limit=100&order%5Bchapter%5D=desc&offset="
                    + ((page - 1) * size),
                null);
    var nodes = data.path(mu ? "results" : "data");
    if (!nodes.isArray()) throw new IllegalArgumentException("We couldn’t read the chapter list. Try again later.");
    var list = new ArrayList<Release>();
    for (var node : nodes) {
      var r = node.path(mu ? "record" : "attributes");
      String label = r.path("chapter").asString("").strip();
      if(evidence&&!mu){
        if(label.isEmpty())label=r.path("title").asString("").strip();
        if(label.isEmpty()||label.length()>100||!"en".equals(r.path("translatedLanguage").asString("")))
          throw new IllegalArgumentException("Incomplete English chapter evidence.");
      }
      String date = r.path(mu ? "release_date" : "publishAt").asString("");
      if (!label.isEmpty() && label.length() <= 100 && (mu || "en".equals(r.path("translatedLanguage").asString(""))))
        list.add(
            new Release(
                label,
                date.substring(0, Math.min(10, date.length())),
                mu ? "" : r.path("title").asString(""),
                mu ? null : dexReader(node.path("id").asString(""), r.path("translatedLanguage").asString(""))));
    }
    if(evidence && (!data.path("total").isNumber() || nodes.isEmpty() && (page-1)*size<data.path("total").asInt(0)))
      throw new IllegalArgumentException("Incomplete chapter page.");
    return new Page(
        list, nodes.size() > 0 && page * size < data.path(mu ? "total_hits" : "total").asInt(0));
  }
}
