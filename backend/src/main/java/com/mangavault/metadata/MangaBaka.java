package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import io.github.resilience4j.ratelimiter.*;
import java.time.Duration;
import java.util.*;
import java.util.stream.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.*;

@Component
class MangaBaka implements MetadataProvider {
  private static final java.util.concurrent.ConcurrentMap<String,java.util.concurrent.atomic.LongAdder> attempts=new java.util.concurrent.ConcurrentHashMap<>();
  static boolean allowed(String key){
    return Boolean.parseBoolean(System.getenv().getOrDefault("SOURCE_"+key.toUpperCase(Locale.ROOT),
        Set.of("nu","mad","wt").contains(key.toLowerCase(Locale.ROOT))?"false":"true"));
  }
  static void requireSource(String key){
    if(!allowed(key))throw new IllegalArgumentException("This site is turned off for this library.");
  }
  static void recordFetch(String key){
    attempts.computeIfAbsent(key,k->new java.util.concurrent.atomic.LongAdder()).increment();
  }
  static Map<String,Long> counters(){
    var hits=new TreeMap<String,Long>();
    attempts.forEach((k,v)->hits.put(k,v.sum()));
    return hits;
  }
  final RestClient rest;
  final Cache<String, List<Comic>> cache =
      Caffeine.newBuilder().expireAfterWrite(Duration.ofHours(6)).maximumSize(300).build();
  final RateLimiter limiter;
  final boolean active;

  MangaBaka(@Value("${vault.metadata}") boolean active, @Value("${vault.interval}") long interval) {
    this.active = active;
    limiter =
        RateLimiter.of(
            "mangabaka",
            RateLimiterConfig.custom()
                .limitForPeriod(1)
                .limitRefreshPeriod(Duration.ofMillis(Math.max(2200, interval)))
                .timeoutDuration(Duration.ofSeconds(6))
                .build());
    var f = new SimpleClientHttpRequestFactory();
    f.setConnectTimeout(6000);
    f.setReadTimeout(10000);
    rest =
        RestClient.builder()
            .baseUrl("https://api.mangabaka.org/v1/series")
            .defaultHeader("User-Agent", com.mangavault.common.Brand.NAME+"/0.5 personal tracker")
            .requestFactory(f)
            .build();
  }

  public boolean enabled() {
    return active;
  }

  private synchronized JsonNode fetch(String path, String q) {
    requireSource("MB");
    if (!active || !limiter.acquirePermission()) throw new IllegalStateException();
    recordFetch("MangaBaka");
    return rest.get().uri(path, q).retrieve().body(JsonNode.class).path("data");
  }

  public Comic get(long id) {
    return comic(fetch("/{id}", String.valueOf(id)));
  }

  public List<Comic> search(String q) {
    return cache.get(
        q,
        k -> {
          JsonNode array =
              fetch(
                  k.isBlank()
                      ? "/search?sort_by=popularity_asc&limit=30"
                      : "/search?q={q}&limit=20",
                  k);
          if (!array.isArray()) throw new IllegalStateException();
          var results = new ArrayList<Comic>();
          for (var n : array) if (valid(n)) results.add(comic(n));
          return results;
        });
  }

  BrowsePage browse(String format, int page, String query) {
    String path =
        "/search?type="
            + format
            + "&limit=24&page="
            + page
            + (query.isBlank() ? "&sort_by=popularity_asc" : "&q={q}");
    var rows = fetch(path, query);
    if (!rows.isArray()) throw new IllegalArgumentException("Unavailable catalogue");
    List<Comic> hits = new ArrayList<>();
    for (var row : rows)
      if (valid(row) && format.equals(row.path("type").asString(""))) hits.add(comic(row));
    return new BrowsePage(List.copyOf(hits), rows.size() >= 24);
  }

  static boolean valid(JsonNode n) {
    return n.path("state").asString("").equals("active")
        && Set.of("manga", "manhwa", "manhua", "oel", "novel", "other")
            .contains(n.path("type").asString(""))
        && !n.path("content_rating").asString("").equals("pornographic");
  }

  static String join(JsonNode n, String key) {
    return StreamSupport.stream(n.path(key).spliterator(), false)
        .map(x -> key.equals("titles") ? x.path("title").asString("") : x.asString(""))
        .filter(s -> !s.isBlank())
        .map(s -> key.equals("genres") ? s.replace('_', ' ') : s)
        .distinct()
        .limit(80)
        .collect(Collectors.joining(", "));
  }

  static Integer chapters(JsonNode n) {
    String value = n.path("total_chapters").asString("").strip();
    if (!value.matches("[1-9][0-9]{0,8}")) return null;
    return Integer.valueOf(value);
  }

  static Comic comic(JsonNode n) {
    if (!valid(n)) throw new IllegalArgumentException("Not an active comic");
    String cover =
        n.path("cover")
            .path("url_template")
            .asString("")
            .replace("{width}", "360")
            .replace("{format}", "jpg");
    if (!cover.startsWith("https://cdn.mangabaka.org/")) {
      String raw = n.path("cover").path("raw").path("url").asString("");
      cover =
          raw.startsWith("https://images.mangabaka.dev/")
              ? "https://cdn.mangabaka.org/plain/w360/"
                  + Base64.getUrlEncoder()
                      .withoutPadding()
                      .encodeToString(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                  + ".jpg"
              : "";
    }
    String url = n.path("canonical_url").asString("");
    String tags = join(n, "tags");
    if (tags.contains("Overpowered Male Lead")) tags += ", OP MC";
    if (tags.contains("Male Protagonist")) tags += ", Male MC";
    Taxonomy labels = Taxonomy.from(join(n, "genres"), tags);
    String mu = n.path("source").path("manga_updates").path("id").asString("");
    return new Comic(
        n.path("id").asLong(),
        n.path("title").asString(),
        join(n, "titles"),
        n.path("type").asString(),
        labels.genre(),
        labels.tags(),
        join(n, "authors"),
        join(n, "artists"),
        n.path("description").asString("").replaceAll("<[^>]{1,500}>", ""),
        cover,
        url.startsWith("https://mangabaka.org/") ? url : "",
        n.path("year").isNumber() ? n.path("year").asInt() : null,
        n.path("status").asString(""),
        n.path("rating").isNumber() ? n.path("rating").asDouble() : null,
        chapters(n),
        mu.matches("[a-z0-9]{1,12}") ? mu : null);
  }
}
