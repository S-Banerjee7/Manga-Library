package com.mangavault.backup;

import com.mangavault.importer.Parser;
import com.mangavault.library.*;
import com.mangavault.library.Library;
import com.mangavault.metadata.*;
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
  final Pictures pictures;
  final Releases releases;
  final ObjectMapper mapper;

  record Backup(
      int version,
      List<Map<String, Object>> entries,
      List<Map<String, Object>> chapters,
      List<Map<String, Object>> history,
      List<Map<String, Object>> marks) {}

  @Transactional(readOnly = true)
  public String export(long owner, String format) throws IOException {
    var rows =
        db.queryForList(
            "select c.summary source_summary,c.publication source_publication,c.total"
                + " source_total,c.mu_id,e.summary_override,e.publication_override,e.source_url"
                + " reading_url,e.external_cover,e.feed_override,a.image art,rf.releases"
                + " manual_json,e.edition,e.sync_state,e.id,e.title,e.chapter,e.rating,e.status,e.favorite,e.notes,e.shelves,e.manga,e.added,e.modified,e.last_read,e.genre_override,e.tag_override,c.title"
                + " source_title,c.genres source_genres,c.tags source_tags,c.format"
                + " source_format,c.url source_url,c.cover"
                + " cover_url,coalesce(e.genre_override,c.genres)"
                + " genres,coalesce(e.tag_override,c.tags) tags from entries e left join catalogue"
                + " c on c.id=e.manga left join artwork a on a.entry_id=e.id left join"
                + " release_feeds rf on rf.feed_key=concat('local:',e.id) where owner=? order by"
                + " e.id",
            owner);
    StringWriter out = new StringWriter();
    switch (format) {
      case "json" -> {
        return mapper.writeValueAsString(
            new Backup(
                4,
                rows,
                db.queryForList(
                    "select h.* from chapters h join entries e on e.id=h.entry_id where e.owner=?"
                        + " order by h.id",
                    owner),
                db.queryForList(
                    "select h.* from history h join entries e on e.id=h.entry_id where e.owner=?"
                        + " order by h.id",
                    owner),
                db.queryForList(
                    """
                    select m.manga,m.bookmark,m.favorite,c.title source_title,c.genres source_genres,
                       c.tags source_tags,c.format source_format,c.url source_url,c.cover cover_url,
                       c.summary source_summary,c.publication source_publication,c.total source_total,c.mu_id
                    from reader_marks m join catalogue c on m.manga=c.id where m.owner=? and (m.favorite or m.bookmark)
                    """,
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
    if ((b.version < 1 || b.version > 4)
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
      if (manga != null) cache(r);
      String genre = (String) r.get("genre_override"), tags = (String) r.get("tag_override");
      if (genre != null && genre.contains(",")) {
        var labels = Taxonomy.from(genre, tags == null ? (String) r.get("source_tags") : tags);
        genre = labels.genre();
        tags = labels.tags();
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
          Labels.restoreValue(genre),
          Labels.restoreValue(tags),
          id);
      if (b.version >= 3) {
        db.update(
            "update entries set edition=? where id=?",
            com.mangavault.library.Matches.format((String) r.get("edition")),
            id);
        String cover = (String) r.get("external_cover");
        db.update(
            "update entries set"
                + " summary_override=?,publication_override=?,external_cover=?,sync_state=? where"
                + " id=?",
            Details.summary((String) r.get("summary_override")),
            Details.publication((String) r.get("publication_override")),
            Covers.allowed(cover) ? cover : null,
            "deferred".equals(r.get("sync_state"))
                ? "deferred"
                : "review".equals(r.get("sync_state"))
                    ? "review"
                    : manga != null && r.get("source_summary") != null ? "matched" : "queued",
            id);
        if (r.get("art") != null) pictures.set(id, (String) r.get("art"));
        StringJoiner chapters = new StringJoiner(",");
        if (r.get("manual_json") instanceof String json)
          for (var ch : mapper.readTree(json)) chapters.add(ch.path("label").asString(""));
        releases.source(
            id,
            (String) r.get("reading_url"),
            "off".equals(r.get("feed_override")),
            chapters.toString());
      }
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
    if (b.version >= 4 && b.marks != null) {
      if (b.marks.size() > 50000) throw new IllegalArgumentException("Invalid marks");
      for (var mark : b.marks) {
        cache(mark);
        db.update(
            "insert into reader_marks(owner,manga,bookmark,favorite) values(?,?,?,?) as n on"
                + " duplicate key update bookmark=n.bookmark,favorite=n.favorite",
            owner,
            mark.get("manga"),
            mark.get("bookmark"),
            mark.get("favorite"));
      }
    }
    return ids.size();
  }

  private void cache(Map<String, Object> r) {
    var labels = Taxonomy.from((String) r.get("source_genres"), (String) r.get("source_tags"));
    String url = Objects.toString(r.get("source_url"), ""),
        cover = Objects.toString(r.get("cover_url"), ""),
        mu = Objects.toString(r.get("mu_id"), "");
    db.update(
        """
        insert into catalogue(id,title,genres,tags,format,url,cover,summary,publication,total,mu_id)
        values(?,?,?,?,?,?,?,?,?,?,?) as n on duplicate key update
        summary=coalesce(nullif(catalogue.summary,''),n.summary),publication=coalesce(nullif(catalogue.publication,''),n.publication),
        total=coalesce(catalogue.total,n.total),mu_id=coalesce(catalogue.mu_id,n.mu_id),
        genres=coalesce(nullif(catalogue.genres,''),n.genres),tags=coalesce(nullif(catalogue.tags,''),n.tags),
        cover=coalesce(nullif(catalogue.cover,''),n.cover)
        """,
        r.get("manga"),
        Objects.toString(r.get("source_title"), (String) r.get("title")),
        labels.genre(),
        labels.tags(),
        r.get("source_format"),
        (url.startsWith("https://mangabaka.org/")
                || url.startsWith("https://www.mangaupdates.com/series/"))
            ? url
            : "",
        (Covers.allowed(cover) || cover.startsWith("https://cdn.mangabaka.org/plain/w360/"))
            ? cover
            : "",
        r.get("source_summary"),
        r.get("source_publication"),
        r.get("source_total"),
        mu.matches("[a-z0-9]{1,12}") ? mu : null);
  }

  @Transactional
  public int enrich(long owner, Backup b) {
    if ((b.version != 3 && b.version != 4) || b.entries == null || b.entries.size() > 50000)
      throw new IllegalArgumentException("Select a v3 or newer backup.");
    int count = 0;
    for (var r : b.entries) {
      if (!(r.get("manga") instanceof Number manga)) continue;
      String key = Parser.key((String) r.get("title"));
      var matches =
          db.queryForList(
              "select id,manga,title_key from entries where owner=? and (title_key=? or manga=?)"
                  + " for update",
              owner,
              key,
              manga);
      if (matches.size() != 1) continue;
      var entry = matches.getFirst();
      if (!key.equals(entry.get("title_key"))
          || entry.get("manga") instanceof Number n && n.longValue() != manga.longValue()) continue;
      cache(r);
      db.update(
          "update entries set sync_state=if(manga is null,?,sync_state),manga=?,revision=revision+1"
              + " where id=?",
          "review".equals(r.get("sync_state")) ? "review" : "matched",
          manga,
          entry.get("id"));
      com.mangavault.library.Library.adoptFavorite(db, ((Number) entry.get("id")).longValue());
      count++;
    }
    return count;
  }
}
