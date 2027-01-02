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
public class Portability {
  final JdbcTemplate db;
  final Library library;
  final Pictures pictures;
  final Releases releases;
  final ObjectMapper mapper;

  public record Backup(
      int version,
      List<Map<String, Object>> entries,
      List<Map<String, Object>> chapters,
      List<Map<String, Object>> history,
      List<Map<String, Object>> marks, List<String> collections,List<Map<String,Object>> sessions) {}

  @Transactional(readOnly = true)
  public String export(long owner, String format) throws IOException {
    var rows =
        db.queryForList(
            "select c.edition_uid,c.aliases source_aliases,c.authors source_authors,c.artists source_artists,c.published source_year,c.summary source_summary,c.publication source_publication,c.total"
                + " source_total,c.mu_id,e.summary_override,e.publication_override,e.source_url"
                + " reading_url,cast(e.reader_destinations as char character set utf8mb4) reader_destinations,e.reader_pattern,e.external_cover,e.feed_override,a.image art,rf.releases"
                + " manual_json,e.reading_start,e.start_edition,e.original_title,e.alerts_excluded,exists(select 1 from lily_tracking t where t.entry_id=e.id)+0 custom_alert,e.local_bookmark,e.status_since,e.edition,e.sync_state,e.id,e.title,e.chapter,e.rating,e.status,e.favorite,e.notes,e.shelves,e.manga,e.added,e.modified,e.last_read,e.genre_override,e.tag_override,c.title"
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
                5,
                rows,
                db.queryForList(
                    "select h.* from chapters h join entries e on e.id=h.entry_id where e.owner=?"
                        + " order by h.id",
                    owner),
                db.queryForList(
                    "select h.id,h.entry_id,h.previous,h.current_label,h.source,h.happened,h.prior_read,h.undone,h.origin,"
                        + "date_format(h.report_day,'%Y-%m-%d') report_day,h.report_zone,h.event_uid,h.session_uid,h.reverses,h.credit_from,h.credit_to,h.active_gain,h.activity_basis,h.credit_labels "
                        + "from history h join entries e on e.id=h.entry_id where e.owner=?"
                        + " order by h.id",
                    owner),
                db.queryForList(
                    """
                    select c.edition_uid,c.aliases source_aliases,c.authors source_authors,c.artists source_artists,c.published source_year,m.manga,m.bookmark,m.favorite,c.title source_title,c.genres source_genres,
                       c.tags source_tags,c.format source_format,c.url source_url,c.cover cover_url,
                       c.summary source_summary,c.publication source_publication,c.total source_total,c.mu_id
                    from reader_marks m join catalogue c on m.manga=c.id where m.owner=? and (m.favorite or m.bookmark)
                    """,
                    owner),
                db.queryForList("select name from collection_names where owner=?", String.class, owner),
                db.queryForList("""
                    select r.entry_id,r.uid,r.edition_key,r.start_label,r.current_label,r.original_target,r.target,
                      r.full_pass,r.eligible,r.phase,date_format(r.started,'%Y-%m-%d %H:%i:%s.%f') started,
                      date_format(r.closed,'%Y-%m-%d %H:%i:%s.%f') closed
                    from rereads r join entries e on e.id=r.entry_id where e.owner=? order by r.entry_id,r.started,r.uid
                    """,owner)));
      }
      case "txt" -> {
        rows = new ArrayList<>(rows);
        rows.sort(Comparator.comparing(row -> Objects.toString(row.get("title"), ""), String.CASE_INSENSITIVE_ORDER));
        for (var r : rows)
          out.write((r.get("title") + " " + Objects.toString(r.get("chapter"), "")).stripTrailing() + "\n");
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
                "tags",
                "sync_state",
                "source_title",
                "source_url",
                "source_format",
                "source_publication",
                "source_total",
                "mu_id",
                "reading_url",
                "publication_override");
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
    return restoreMode(owner, b, "restore", unused -> {});
  }

  @Transactional
  public int restoreMode(long owner, Backup b, String mode, java.util.function.IntConsumer progress) {
    boolean merge = "merge".equals(mode), replace = "replace".equals(mode);
    if (!merge && !replace && !"restore".equals(mode)) throw new IllegalArgumentException("Unknown mode");
    if ((b.version < 1 || b.version > 5)
        || (b.version==5 && b.sessions==null)
        || b.entries == null
        || b.entries.size() > 50000
        || b.chapters == null
        || b.history == null) throw new IllegalArgumentException("Invalid backup");
    db.queryForObject("select id from accounts where id=? for update", Long.class, owner);
    if (!db.queryForList("select id from jobs where owner=? and state in ('running','paused','reversing') for update", owner).isEmpty())
      throw new IllegalArgumentException("Finish or cancel active imports first.");
    var existing = db.queryForList("select title_key,manga from entries where owner=? for update", owner);
    if (!merge && !replace && !existing.isEmpty())
      throw new IllegalArgumentException("Your library has titles. Choose Merge to keep them.");
    if (replace) {
      if (b.entries.isEmpty()) throw new IllegalArgumentException("Cannot replace with an empty library.");
      db.update("delete f from release_feeds f join entries e on f.feed_key=concat('local:',e.id) where e.owner=?", owner);
      db.update("delete from entries where owner=?", owner);
      db.update("delete from reader_marks where owner=?", owner);
      db.update("delete from collection_names where owner=?", owner);
    }
    Set<String> titles = new HashSet<>();
    Set<Long> links = new HashSet<>();
    if (merge) for (var row : existing) {
      titles.add((String)row.get("title_key"));
      if (row.get("manga") instanceof Number n) links.add(n.longValue());
    }
    int processed = 0;
    long total = b.entries.size() + (long)b.chapters.size() + b.history.size()
        + (b.marks == null ? 0 : b.marks.size());
    Map<Object, Long> ids = new HashMap<>();
    Set<Object> seen = new HashSet<>();
    for (var r : b.entries) {
      progress.accept((int)(processed++ * 99L / total));
      if (r.get("id") == null || !seen.add(r.get("id"))) throw new IllegalArgumentException("Missing or duplicate backup ID");
      String title = (String) r.get("title");
      Number manga = (Number) r.get("manga");
      String key = Parser.key(Parser.clean(title));
      if (merge && (titles.contains(key) || manga != null && links.contains(manga.longValue()))) continue;
      titles.add(key);
      if (manga != null) links.add(manga.longValue());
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
      var inserted = db.queryForMap("select revision,favorite from entries where id=?", id);
      library.edit(
          owner,
          id,
          new Library.Edit(
              ((Number)inserted.get("revision")).longValue(),
              (String) r.get("status"),
              r.get("rating") == null ? null : new java.math.BigDecimal(r.get("rating").toString()),
              Boolean.TRUE.equals(r.get("favorite")) || Boolean.TRUE.equals(inserted.get("favorite")),
              (String) r.get("notes"),
              (String) r.get("shelves"),
              manga == null ? null : manga.longValue(),
              title),true,true);
      String original=Parser.clean(Objects.toString(r.get("original_title"),title));
      Parser.validate(original,"");
      if(r.get("reading_start") instanceof String start && !start.isBlank()){
        Parser.validate("Position",start);
        db.update("update entries set reading_start=?,start_edition=? where id=?",start,r.get("start_edition"),id);
      }
      db.update("update entries set original_title=?,alerts_excluded=? where id=?",original,
          Boolean.TRUE.equals(r.get("alerts_excluded")) || "1".equals(String.valueOf(r.get("alerts_excluded"))),id);
      if("1".equals(String.valueOf(r.get("custom_alert"))))db.update("insert ignore into lily_tracking(entry_id) values(?)",id);
      db.update("update entries set local_bookmark=?, status_since=? where id=?",
          Boolean.TRUE.equals(r.get("local_bookmark")),r.get("status_since"),id);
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
        if (r.get("reader_destinations") instanceof String pins)
          com.mangavault.metadata.Destinations.restore(db,mapper,id,pins);
        if (r.get("reader_pattern") instanceof String pattern)
          db.update("update entries set reader_pattern=? where id=?", ChapterReaders.pattern(pattern), id);
        releases.source(
            id,
            (String) r.get("reading_url"),
            "off".equals(r.get("feed_override")),
            chapters.toString());
      }
    }
    for (var c : b.chapters) {
      progress.accept((int)(processed++ * 99L / total));
      if (!seen.contains(c.get("entry_id"))) throw new IllegalArgumentException("Unknown chapter owner");
      if (!ids.containsKey(c.get("entry_id"))) continue;
      db.update(
          "insert into chapters(entry_id,label,is_read,sort_no) values(?,?,?,?)",
          ids.get(c.get("entry_id")),
          c.get("label"),
          c.get("is_read"),
          c.get("sort_no"));
    }
    var sessions=new HashSet<String>();
    if(b.sessions!=null) for(var pass:b.sessions) {
      Object prior=pass.get("entry_id");
      if(!seen.contains(prior)) throw new IllegalArgumentException("Unknown session owner");
      if(!ids.containsKey(prior)) continue;
      String uid=UUID.fromString((String)pass.get("uid")).toString();
      sessions.add(prior+"/"+uid);
      db.update("""
          insert into rereads(entry_id,uid,edition_key,start_label,current_label,original_target,target,
          full_pass,eligible,phase,started,closed,open_slot) values(?,?,?,?,?,?,?,?,?,?,?,?,?)
          """,ids.get(prior),uid,pass.get("edition_key"),pass.get("start_label"),pass.get("current_label"),
          pass.get("original_target"),pass.get("target"),pass.get("full_pass"),pass.get("eligible"),pass.get("phase"),
          pass.get("started"),pass.get("closed"),Set.of("active","paused").contains(pass.get("phase")) ? 1 : null);
    }
    for (var h : b.history) {
      progress.accept((int)(processed++ * 99L / total));
      if (!seen.contains(h.get("entry_id"))) throw new IllegalArgumentException("Unknown history owner");
      if (!ids.containsKey(h.get("entry_id"))) continue;
      if((h.get("session_uid")!=null || "reread".equals(h.get("source"))) &&
          !sessions.contains(h.get("entry_id")+"/"+h.get("session_uid")))
        throw new IllegalArgumentException("Unknown rereading session");
      db.update(
          "insert into history(entry_id,previous,current_label,source,happened,prior_read,undone,origin,"
              + "report_day,report_zone,event_uid,session_uid,reverses,credit_from,credit_to,active_gain,activity_basis,credit_labels) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
          ids.get(h.get("entry_id")),
          h.get("previous"),
          h.get("current_label"),
          h.get("source"),
          h.get("happened"),
          h.get("prior_read"),
          h.get("undone"),
          h.get("origin"),h.get("report_day"),h.get("report_zone"),h.get("event_uid"),h.get("session_uid"),h.get("reverses"),
          h.get("credit_from"),h.get("credit_to"),h.get("active_gain"),h.get("activity_basis"),h.get("credit_labels"));
    }
    if (b.version >= 4 && b.marks != null) {
      if (b.marks.size() > 50000) throw new IllegalArgumentException("Invalid marks");
      for (var mark : b.marks) {
        progress.accept((int)(processed++ * 99L / total));
        if (merge && !db.queryForList("select manga from reader_marks where owner=? and manga=?", owner, mark.get("manga")).isEmpty()) continue;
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
    if (b.collections != null) for (String name : b.collections) {
      if (name.isBlank() || name.length()>100 || name.contains(","))
        throw new IllegalArgumentException("Invalid collection name.");
      db.update("insert into collection_names(owner,name) values(?,?) on duplicate key update name=name",
          owner,name.strip());
    }
    progress.accept(99);
    return ids.size();
  }

  private void cache(Map<String, Object> r) {
    long sourceId=((Number)r.get("manga")).longValue();
    String uid=r.get("edition_uid")==null?UUID.randomUUID().toString():UUID.fromString(r.get("edition_uid").toString()).toString();
    if(!db.queryForList("select 1 from catalogue where edition_uid=? and id<>? for update",uid,sourceId).isEmpty())
      throw new IllegalArgumentException("The backup edition conflicts with an existing catalogue ID.");
    var labels = Taxonomy.from((String) r.get("source_genres"), (String) r.get("source_tags"));
    String url = Objects.toString(r.get("source_url"), ""),
        cover = Objects.toString(r.get("cover_url"), ""),
        mu = Objects.toString(r.get("mu_id"), "");
    db.update(
        """
        insert into catalogue(id,title,genres,tags,format,url,cover,summary,publication,total,mu_id,
          aliases,authors,artists,published,edition_uid)
        values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) as n on duplicate key update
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
                || url.matches("https://kitsu[.]app/manga/[0-9]+")
                || url.startsWith("https://www.mangaupdates.com/series/"))
            ? url
            : "",
        (Covers.allowed(cover) || cover.startsWith("https://cdn.mangabaka.org/plain/w360/"))
            ? cover
            : "",
        r.get("source_summary"),
        r.get("source_publication"),
        r.get("source_total"),
        mu.matches("[a-z0-9]{1,12}") ? mu : null,
        r.get("source_aliases"),r.get("source_authors"),r.get("source_artists"),r.get("source_year"),uid);
    EditionSources.record(db,sourceId);
  }

  @Transactional
  public int enrich(long owner, Backup b) {
    if ((b.version != 3 && b.version != 4 && b.version != 5) || b.entries == null || b.entries.size() > 50000)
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
