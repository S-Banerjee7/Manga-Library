package com.mangavault.backup;

import com.mangavault.library.Labels;
import com.mangavault.library.Library;
import java.io.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
class Portability {
  final JdbcTemplate db;
  final Library library;
  final ObjectMapper mapper;

  record Backup(
      int version,
      List<Map<String, Object>> entries,
      List<Map<String, Object>> chapters,
      List<Map<String, Object>> history) {}

  @Transactional(readOnly = true)
  public String export(long owner, String format) throws IOException {
    var rows =
        db.queryForList(
            "select"
                + " e.id,e.title,e.chapter,e.rating,e.status,e.favorite,e.notes,e.shelves,e.manga,e.added,e.modified,e.last_read,e.genre_override,e.tag_override,c.title"
                + " source_title,c.genres source_genres,c.tags source_tags,c.format"
                + " source_format,c.url source_url,c.cover"
                + " cover_url,coalesce(e.genre_override,c.genres)"
                + " genres,coalesce(e.tag_override,c.tags) tags from entries e left join catalogue"
                + " c on c.id=e.manga where owner=? order by e.id",
            owner);
    StringWriter out = new StringWriter();
    switch (format) {
      case "json" -> {
        return mapper.writeValueAsString(
            new Backup(
                2,
                rows,
                db.queryForList(
                    "select h.* from chapters h join entries e on e.id=h.entry_id where e.owner=?"
                        + " order by h.id",
                    owner),
                db.queryForList(
                    "select h.* from history h join entries e on e.id=h.entry_id where e.owner=?"
                        + " order by h.id",
                    owner)));
      }
      case "txt" -> {
        for (var r : rows)
          out.write((r.get("title") + " " + r.get("chapter")).stripTrailing() + "\n");
      }
      case "csv" -> {
        var columns =
            List.of(
                "title",
                "chapter",
                "rating",
                "status",
                "favorite",
                "notes",
                "shelves",
                "manga",
                "genres",
                "tags");
        try (var csv = new CSVPrinter(out, CSVFormat.DEFAULT)) {
          csv.printRecord(columns);
          for (var r : rows)
            csv.printRecord(
                columns.stream()
                    .map(k -> Objects.toString(r.get(k), ""))
                    .map(s -> s.matches("(?s)^[\\s]*[=+@-].*") ? "'" + s : s)
                    .toList());
        }
      }
      default -> throw new IllegalArgumentException("Choose txt, csv or json");
    }
    return out.toString();
  }

  @Transactional
  public int restore(long owner, Backup b) {
    if ((b.version != 1 && b.version != 2)
        || b.entries == null
        || b.entries.size() > 50000
        || b.chapters == null
        || b.history == null) throw new IllegalArgumentException("Invalid backup");
    if (db.queryForObject("select count(*) from entries where owner=?", Long.class, owner) > 0)
      throw new IllegalArgumentException("Restore requires an empty library");
    Map<Object, Long> ids = new HashMap<>();
    for (var r : b.entries) {
      String title = (String) r.get("title");
      Number manga = (Number) r.get("manga");
      if (manga != null) {
        String url = Objects.toString(r.get("source_url"), "");
        String cover = Objects.toString(r.get("cover_url"), "");
        db.update(
            "insert into catalogue(id,title,genres,tags,format,url,cover) values(?,?,?,?,?,?,?) on"
                + " duplicate key update id=id",
            manga,
            Objects.toString(r.get("source_title"), title),
            r.get("source_genres") instanceof String genres ? genres.replace('_', ' ') : null,
            r.get("source_tags"),
            r.get("source_format"),
            url.startsWith("https://mangabaka.org/") ? url : "",
            cover.startsWith("https://cdn.mangabaka.org/plain/w360/") ? cover : "");
      }
      long id =
          library.add(
              owner,
              new Library.Add(
                  title, (String) r.get("chapter"), manga == null ? null : manga.longValue()));
      if (ids.put(r.get("id"), id) != null) throw new IllegalArgumentException("Duplicate ID");
      library.edit(
          owner,
          id,
          new Library.Edit(
              0L,
              (String) r.get("status"),
              r.get("rating") == null ? null : new java.math.BigDecimal(r.get("rating").toString()),
              Boolean.TRUE.equals(r.get("favorite")),
              (String) r.get("notes"),
              (String) r.get("shelves"),
              manga == null ? null : manga.longValue(),
              title));
      db.update(
          "update entries set"
              + " added=?,modified=?,last_read=?,genre_override=?,tag_override=?,sync_state='queued'"
              + " where id=?",
          r.get("added"),
          r.get("modified"),
          r.get("last_read"),
          Labels.restoreValue((String) r.get("genre_override")),
          Labels.restoreValue((String) r.get("tag_override")),
          id);
    }
    for (var c : b.chapters)
      db.update(
          "insert into chapters(entry_id,label,is_read,sort_no) values(?,?,?,?)",
          ids.get(c.get("entry_id")),
          c.get("label"),
          c.get("is_read"),
          c.get("sort_no"));
    for (var h : b.history)
      db.update(
          "insert into history(entry_id,previous,current_label,source,happened,prior_read,undone)"
              + " values(?,?,?,?,?,?,?)",
          ids.get(h.get("entry_id")),
          h.get("previous"),
          h.get("current_label"),
          h.get("source"),
          h.get("happened"),
          h.get("prior_read"),
          h.get("undone"));
    return ids.size();
  }
}
