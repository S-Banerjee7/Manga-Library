package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class Covers {
  final com.mangavault.auth.Owner owner;
  final JdbcTemplate db;
  final MetadataProvider metadata;
  final ReleaseClient releases;
  private final Cache<Long,String> recovered=Caffeine.newBuilder().maximumSize(120)
      .expireAfterWrite(Duration.ofMinutes(30)).build();
  private final java.util.concurrent.Semaphore recovery=new java.util.concurrent.Semaphore(1);
  // Only public, allowlisted artwork is cached. Uploaded images stay owner-scoped.
  private final Cache<String, byte[]> art =
      Caffeine.newBuilder()
          .maximumWeight(24L * 1024 * 1024)
          .weigher((String key, byte[] value) -> value.length)
          .expireAfterWrite(Duration.ofMinutes(45))
          .build();
  private final HttpClient client =
      HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(6))
          .followRedirects(HttpClient.Redirect.NEVER)
          .build();

  static boolean kitsu(String url) {
    return url != null && url.matches("https://media[.]kitsu[.]app/manga/(?:poster_images/[1-9][0-9]{0,8}/(medium|large|small|original)[.]jpg|"+
        "[1-9][0-9]{0,8}/poster_image/(medium|large|small|original)-[a-f0-9]{32}[.]jpe?g)");
  }

  public static boolean allowed(String url) {
    return url != null
        && (kitsu(url) || url.matches("https://(www[.])?novelupdates[.]com/wp-content/uploads/[a-zA-Z0-9_/-]+[.]jpe?g")
            || url.matches("https://cdn\\.mangaupdates\\.com/image/(?:thumb/)?[a-zA-Z0-9_-]+[.](?:jpe?g|png)")
            || url.matches(
                "https://uploads\\.mangadex\\.org/covers/[a-f0-9-]{36}/[a-f0-9-]{36}\\.(jpg|png|jpeg)\\.256\\.jpg"));
  }

  @GetMapping("/api/admin/providers")
  java.util.Map<String,Long> counters(){return MangaBaka.counters();}

  @GetMapping("/api/library/{id}/source-cover")
  ResponseEntity<byte[]> external(@PathVariable long id) {
    var url =
        db.queryForObject(
            "select external_cover from entries where owner=? and id=?",
            String.class,
            owner.id(),
            id);
    if (!metadata.enabled() || !allowed(url)) return ResponseEntity.notFound().build();
    return download(url);
  }

  @GetMapping("/api/covers/{id}")
  ResponseEntity<byte[]> cover(@PathVariable long id) {
    if (!metadata.enabled()) return ResponseEntity.notFound().build();
    String url = db.queryForObject("select cover from catalogue where id=?", String.class, id);
    if(id<0 && (url==null||url.isBlank()) && MangaBaka.allowed("MU")){
      String cached=recovered.getIfPresent(id);
      if(cached==null&&recovery.tryAcquire()){
        try{
          cached=recovered.get(id,k->{
            try{return releases.refresh(k).cover();}catch(RuntimeException unavailable){return "";}
          });
        }finally{recovery.release();}
      }
      url=cached;
    }
    if (allowed(url)) return download(url);
    if (url == null
        || !url.matches("https://cdn\\.mangabaka\\.org/plain/w360/[a-zA-Z0-9_-]+=*\\.jpg"))
      return ResponseEntity.notFound().build();
    return download(url);
  }

  static MediaType format(byte[] bytes){
    if(bytes.length>=3&&bytes[0]==(byte)255&&bytes[1]==(byte)216&&bytes[2]==(byte)255)return MediaType.IMAGE_JPEG;
    if(bytes.length>=8&&java.nio.ByteBuffer.wrap(bytes).getLong()==0x89504e470d0a1a0aL)return MediaType.IMAGE_PNG;
    return null;
  }

  private ResponseEntity<byte[]> picture(byte[] bytes) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(format(bytes))
        .body(bytes);
  }

  private ResponseEntity<byte[]> download(String url) {
    String key=kitsu(url)?"KITSU":url.contains("mangabaka.org/")?"MB":url.contains("mangadex.org/")?"DEX":url.contains("novelupdates.com/")?"NU":"MU";
    if (kitsu(url) && !Boolean.TRUE.equals(db.queryForObject(
        "select kitsu from catalogue_options where id=1", Boolean.class))) return ResponseEntity.notFound().build();
    if(!MangaBaka.allowed(key))return ResponseEntity.notFound().build();
    var hit = art.getIfPresent(url);
    if (hit != null) return picture(hit);
    try {
      MangaBaka.recordFetch(key+" covers");
      var response =
          client.send(
              java.net.http.HttpRequest.newBuilder(URI.create(url))
                  .timeout(Duration.ofSeconds(12))
                  .GET()
                  .build(),
              HttpResponse.BodyHandlers.ofInputStream());
      try (var input = response.body()) {
        String mime=response.headers().firstValue("content-type").orElse("").split(";",2)[0].strip();
        if (response.statusCode()!=200||!java.util.Set.of("image/jpeg","image/png").contains(mime))
          return ResponseEntity.notFound().build();
        byte[] bytes = input.readNBytes(2097153);
        if (bytes.length > 2097152) return ResponseEntity.badRequest().build();
        if(!mime.equals(String.valueOf(format(bytes))))return ResponseEntity.notFound().build();
        art.put(url, bytes);
        return picture(bytes);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return ResponseEntity.status(503).build();
    } catch (java.io.IOException e) {
      return ResponseEntity.status(502).build();
    }
  }
}
