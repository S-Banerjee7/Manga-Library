package com.mangavault.metadata;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class Covers {
  final JdbcTemplate db;
  final MetadataProvider metadata;
  private final HttpClient client =
      HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(6))
          .followRedirects(HttpClient.Redirect.NEVER)
          .build();

  @GetMapping("/api/covers/{id}")
  ResponseEntity<byte[]> cover(@PathVariable long id) {
    if (!metadata.enabled()) return ResponseEntity.notFound().build();
    String url = db.queryForObject("select cover from catalogue where id=?", String.class, id);
    if (url == null
        || !url.matches("https://cdn\\.mangabaka\\.org/plain/w360/[a-zA-Z0-9_-]+=*\\.jpg"))
      return ResponseEntity.notFound().build();
    try {
      var response =
          client.send(
              java.net.http.HttpRequest.newBuilder(URI.create(url))
                  .timeout(Duration.ofSeconds(12))
                  .GET()
                  .build(),
              HttpResponse.BodyHandlers.ofInputStream());
      try (var input = response.body()) {
        if (response.statusCode() != 200
            || !response.headers().firstValue("content-type").orElse("").startsWith("image/jpeg"))
          return ResponseEntity.notFound().build();
        byte[] bytes = input.readNBytes(2097153);
        if (bytes.length > 2097152) return ResponseEntity.badRequest().build();
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.IMAGE_JPEG)
            .body(bytes);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return ResponseEntity.status(503).build();
    } catch (java.io.IOException e) {
      return ResponseEntity.status(502).build();
    }
  }
}
