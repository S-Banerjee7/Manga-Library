package com.mangavault.library;

import com.mangavault.auth.Owner;
import com.mangavault.metadata.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@Transactional
public class Details {
  final Library library;
  final Owner owner;
  final JdbcTemplate db;
  final Releases releases;
  final Pictures pictures;

  public record Fields(
      String title,
      String chapter,
      Long manga,
      Long revision,
      String genre,
      String tags,
      String summary,
      String publication,
      String url,
      Boolean disabled,
      String manual,
      String readerPattern,
      String art,
      String externalCover,
      String format,
      Boolean readNow) {}

  public static String publication(String s) {
    if (s == null || s.isBlank()) return null;
    if (!Set.of("releasing", "completed", "hiatus", "cancelled", "ongoing", "upcoming", "unknown")
        .contains(s)) throw new IllegalArgumentException("Invalid publication status.");
    return s;
  }

  public static String summary(String s) {
    if (s == null || s.isBlank()) return null;
    if (s.length() > 14000)
      throw new IllegalArgumentException("Synopsis must be at most 14,000 characters.");
    return s.strip();
  }

  @PostMapping("/api/library/{id}/confirm")
  void confirm(@PathVariable long id, @RequestBody Map<String, Long> request) {
    long account = owner.id();
    library.lock(account, id, request.getOrDefault("revision", -1L));
    db.update(
        "update entries set sync_state='matched',revision=revision+1 where id=? and manga is not"
            + " null",
        id);
  }

  @PostMapping("/api/titles")
  long add(@RequestBody Fields f) {
    long account = owner.id();
    long id = library.create(account, new Library.Add(f.title, f.chapter, f.manga, f.format, f.readNow),"Website");
    String genre = f.genre == null || f.genre.isBlank() ? null : Labels.valid(f.genre);
    String tags = f.tags == null || f.tags.isBlank() ? null : Labels.restoreValue(f.tags);
    db.update("update entries set genre_override=?,tag_override=? where id=?", genre, tags, id);
    write(id, f);
    return id;
  }

  @PutMapping("/api/library/{id}/details")
  void edit(@PathVariable long id, @RequestBody Fields f) {
    long account = owner.id();
    if (f.revision == null) throw new IllegalArgumentException("Refresh the page.");
    library.lock(account, id, f.revision);
    write(id, f);
    if (f.genre != null && f.tags != null)
      db.update(
          "update entries set genre_override=?,tag_override=? where id=?",
          f.genre.isBlank() ? null : Labels.valid(f.genre),
          Labels.restoreValue(f.tags),
          id);
    db.update("update entries set revision=revision+1,modified=now(6) where id=?", id);
  }

  private void write(long id, Fields f) {
    if (f.art != null) pictures.set(id, f.art);
    String external = f.externalCover;
    if (external != null && !external.isBlank() && !Covers.allowed(external))
      throw new IllegalArgumentException("Choose a supported cover.");
    db.update(
        "update entries set summary_override=?,publication_override=?,external_cover=nullif(?,'')"
            + " where id=?",
        summary(f.summary),
        publication(f.publication),
        external,
        id);
    if (f.readerPattern != null || Boolean.TRUE.equals(f.disabled))
      db.update("update entries set reader_pattern=? where id=?",
          Boolean.TRUE.equals(f.disabled) ? null : ChapterReaders.pattern(f.readerPattern), id);
    String source = ReleaseClient.identify(f.url);
    String format=db.queryForObject("select edition from entries where id=?",String.class,id);
    if (source != null && (source.startsWith("nu:") || source.startsWith("mad:")) && !Boolean.TRUE.equals(f.disabled)) {
      if(format!=null && !"novel".equals(format))throw new IllegalArgumentException("Choose a novel edition for this source.");
      db.update("update entries set edition='novel' where id=? and manga is null and edition is null", id);
    }
    if (source != null && source.startsWith("mb:")) {
      if (f.manga == null || !source.equals("mb:" + f.manga))
        throw new IllegalArgumentException("Load details from this MangaBaka link before saving.");
      library.compatible(format,f.manga);
      db.update("update entries set manga=?,sync_state='matched' where id=?", f.manga, id);
      Library.adoptFavorite(db, id);
    }
    releases.source(id, f.url, Boolean.TRUE.equals(f.disabled), f.manual);
    releases.queue((String) library.one(owner.id(), id).get("feed"));
  }
}
