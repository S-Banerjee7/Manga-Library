package com.mangavault.library;

import com.mangavault.auth.Owner;
import java.io.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class Pictures {
  final JdbcTemplate db;
  final Owner owner;
  static final String PREFIX = "data:image/jpeg;base64,";

  public static String clean(String value) {
    if (value == null || value.isBlank()) return null;
    if (!value.startsWith(PREFIX) || value.length() > 1200000)
      throw new IllegalArgumentException("Choose a smaller JPEG image.");
    var reader = ImageIO.getImageReadersByFormatName("JPEG").next();
    try (var input =
        new MemoryCacheImageInputStream(
            new ByteArrayInputStream(
                Base64.getDecoder().decode(value.substring(PREFIX.length()))))) {
      reader.setInput(input);
      if (reader.getWidth(0) > 1600 || reader.getHeight(0) > 1600) throw new IOException();
      var out = new ByteArrayOutputStream();
      ImageIO.write(reader.read(0), "jpg", out);
      return PREFIX + Base64.getEncoder().encodeToString(out.toByteArray());
    } catch (Exception ex) {
      throw new IllegalArgumentException("Invalid or oversized photo.");
    } finally {
      reader.dispose();
    }
  }

  public void set(long id, String value) {
    var data = clean(value);
    if (data == null) db.update("delete from artwork where entry_id=?", id);
    else
      db.update(
          "insert into artwork(entry_id,image) values(?,?) as n on duplicate key update"
              + " image=n.image",
          id,
          data);
  }

  @GetMapping(value = "/api/library/{id}/art", produces = "image/jpeg")
  ResponseEntity<byte[]> show(@PathVariable long id) {
    String data =
        db.queryForObject(
            "select image from artwork join entries on entry_id=id where entry_id=? and owner=?",
            String.class,
            id,
            owner.id());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(Base64.getDecoder().decode(data.substring(PREFIX.length())));
  }
}
