package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import com.mangavault.metadata.ReleaseClient.Release;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Resolve public editions separately from the shared release index and private progress. */
@Component
@RequiredArgsConstructor
public class ChapterReaders {
  private final ReleaseClient client;
  private final ChapterEvidence evidence;
  private final MetadataProvider provider;
  private final Cache<String,Optional<String>> matches =
      Caffeine.newBuilder().maximumSize(150).expireAfterWrite(Duration.ofHours(4)).build();
  private final Cache<String,ReleaseClient.Page> feeds =
      Caffeine.newBuilder().maximumSize(80).expireAfterWrite(Duration.ofMinutes(30)).build();

  static final String SLOT = "{chapter}";

  public static String pattern(String raw) {
    if (raw == null || raw.isBlank()) return null;
    String value = raw.strip();
    String sample = value.replace(SLOT,"50");
    URI uri = URI.create(ReleaseClient.url(sample));
    if (!value.startsWith("https://" + uri.getRawAuthority() + "/")
        || value.indexOf(SLOT) < 0 || value.indexOf(SLOT) != value.lastIndexOf(SLOT)
        || uri.getRawFragment()!=null || value.length()>1350)
      throw new IllegalArgumentException("Copy a public chapter link starting with https:// and replace the chapter number with {chapter} once.");
    return value;
  }

  static List<Release> apply(List<Release> rows, String template) {
    if (template==null) return rows;
    return rows.stream().map(r -> r.readerUrl()!=null ||
        !r.label().matches("[0-9]{1,18}(?:\\.[0-9]{1,12})?[A-Za-z]?") ? r :
        new Release(r.label(),r.date(),r.title(),template.replace(SLOT,r.label()))).toList();
  }

  static String name(String title) {
    return java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFKC)
        .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
  }

  static Optional<String> choose(JsonNode result, String mu, String title, String format) {
    var ids = new HashSet<String>();
    var names = new HashSet<String>();
    var languages = switch (format.toLowerCase(Locale.ROOT)) {
      case "manhwa" -> Set.of("ko");
      case "manhua" -> Set.of("zh","zh-hk");
      case "manga" -> Set.of("ja");
      default -> Set.<String>of();
    };
    if (languages.isEmpty()) return Optional.empty();
    var rows = result.path("data");
    if (!rows.isArray()) throw new IllegalArgumentException("Reader search unavailable.");
    for (var row : rows) {
      var a = row.path("attributes");
      String id = row.path("id").asString("");
      if (ReleaseClient.dexReader(id,"en")==null ||
          !languages.contains(a.path("originalLanguage").asString(""))) continue;
      String link = a.path("links").path("mu").asString("").strip();
      if (!link.isEmpty() && !mu.isEmpty()) {
        // MangaUpdates references may be an ID, a legacy numeric ID or a canonical series URL.
        if (matchesReference(link,mu))
          ids.add(id);
        continue;
      }
      String wanted = name(title);
      if (wanted.length()<5) continue;
      if (wanted.equals(name(a.path("title").path("en").asString("")))) names.add(id);
      for (var alt : a.path("altTitles"))
        if (wanted.equals(name(alt.path("en").asString("")))) names.add(id);
    }
    if (!ids.isEmpty()) return ids.size()==1 ? ids.stream().findFirst() : Optional.empty();
    return names.size()==1 && result.path("total").asInt(rows.size())<=rows.size()
        ? names.stream().findFirst() : Optional.empty();
  }

  static boolean matchesReference(String link,String mu){
    if(!mu.matches("[a-zA-Z0-9]{1,12}"))return false;
    if(link.startsWith("https://")){
      try{
        URI uri=URI.create(ReleaseClient.url(link));
        if(!Set.of("www.mangaupdates.com","mangaupdates.com").contains(uri.getHost()))return false;
        String[] parts=uri.getPath().split("/");
        return parts.length>=3 && parts[1].equals("series") && parts[2].equalsIgnoreCase(mu);
      }catch(IllegalArgumentException invalid){return false;}
    }
    return link.equalsIgnoreCase(mu) || link.equals(Long.toString(Long.parseLong(mu,36)));
  }

  private Optional<String> find(String key) {
    String title, format, mu = "";
    if (key.startsWith("mu:")) {
      mu = key.substring(3);
      var details = client.metadata(key);
      title = Objects.toString(details.get("title"),"");
      format = Objects.toString(details.get("format"),"");
    } else {
      var comic = provider.get(Long.parseLong(key.substring(3)));
      title = comic.title();
      format = comic.format();
      mu = Objects.toString(comic.muId(),"");
    }
    if (title.isBlank() || !Set.of("manhwa","manga","manhua").contains(format.toLowerCase(Locale.ROOT)))
      return Optional.empty();
    String encoded = URLEncoder.encode(title,StandardCharsets.UTF_8).replace("+","%20");
    var result=client.searchDex(encoded);
    var chosen=choose(result,mu,title,format);
    if(chosen.isEmpty() || mu.isBlank() || result.path("total").asInt(0)>result.path("data").size())return Optional.empty();
    for(var row:result.path("data"))
      if(chosen.get().equals(row.path("id").asString("")) &&
          matchesReference(row.at("/attributes/links/mu").asString("").strip(),mu))return chosen;
    return Optional.empty();
  }

  record Links(String series, List<Release> items, boolean more,List<String> conflicts) {}

  Links links(Map<String,Object> entry, int page) {
    if (page<1 || page>100) throw new IllegalArgumentException("Invalid reader page.");
    var empty = new Links(null,List.of(),false,List.of());
    if (!provider.enabled() || "novel".equals(entry.get("format"))) return empty;
    String key = (String)entry.get("feed");
    if (key==null && entry.get("manga") instanceof Number n && n.longValue()>0) key="mb:"+n;
    if (key==null || !(key.startsWith("mu:") || key.startsWith("mb:"))) return empty;
    // Only public provider titles are used. Never send a private alias to search.
    var match = matches.get(key,this::find);
    if (match.isEmpty()) return empty;
    String dex = "dex:"+match.get();
    var batch = feeds.get(dex+"/"+page, unused -> client.page(dex,page));
    evidence.remember(entry,match.get(),batch.items());
    var known=evidence.read(entry);
    if(known!=null && known.series()==null)return empty;
    return new Links(ReleaseClient.link(dex),batch.items(),batch.more() && page<100,
        known==null?List.of():known.conflicts());
  }
}
