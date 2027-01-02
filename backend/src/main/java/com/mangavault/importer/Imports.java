package com.mangavault.importer;

import static com.mangavault.importer.Parser.*;

import com.mangavault.library.Library;
import java.nio.charset.StandardCharsets;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class Imports {
  final JdbcTemplate db;
  final ObjectMapper mapper;
  final Library library;

  public record Input(String text, String format) {}

  public record Preview(
      String raw,
      String title,
      String chapter,
      boolean review,
      boolean duplicate,
      String existing,
      String decision) {}

  public record Batch(List<Preview> rows, String policy, Boolean creditToday) {
    public Batch(List<Preview> rows,String policy){this(rows,policy,null);}
  }

  static final Set<String> POLICIES = Set.of("keep", "higher", "replace", "skip", "ask");

  public List<Preview> preview(long owner, Input in) {
    if (in.text == null
        || in.text.getBytes(StandardCharsets.UTF_8).length > 5000000
        || in.text.contains("\0"))
      throw new IllegalArgumentException("Choose a text file up to 5 MB or paste a shorter list.");
    var lines = new ArrayList<Line>();
    try {
      String text = in.text.replaceFirst("^\uFEFF", "");
      switch (in.format) {
        case "csv" -> {
          try (var parser = CSVParser.parse(text, CSVFormat.DEFAULT)) {
            for (var r : parser) {
              if (r.getRecordNumber() == 1 && r.get(0).equalsIgnoreCase("title")) continue;
              lines.add(
                  new Line(
                      String.join(",", r.values()),
                      clean(r.get(0)),
                      r.size() > 1 ? clean(r.get(1)) : "",
                      r.size() < 2));
            }
          }
        }
        case "json" -> {
          var root = mapper.readTree(text);
          if (!root.isArray()) root = root.path("entries");
          if (!root.isArray()) throw new IllegalArgumentException();
          for (var r : root) {
            if (r.isString()) lines.add(parse(r.asString()));
            else
              lines.add(
                  new Line(
                      r.toString(),
                      clean(r.path("title").asString("")),
                      clean(r.path("chapter").asString("")),
                      !r.has("chapter") || !r.has("title")));
          }
        }
        case "txt" -> text.lines().filter(s -> !s.isBlank()).map(Parser::parse).forEach(lines::add);
        default -> throw new IllegalArgumentException();
      }
    } catch (Exception e) {
      throw new IllegalArgumentException(
          "Invalid format. Use text lines, CSV title/chapter columns or a JSON array.");
    }
    if (lines.isEmpty() || lines.size() > 50000)
      throw new IllegalArgumentException("Include 1 to 50,000 entries");
    Map<String, String> seen = new HashMap<>();
    Map<String,Set<String>> aliases=new HashMap<>();
    Map<String,String> originals=new HashMap<>();
    db.query("""
        select e.title_key,e.chapter,e.title,c.title,c.aliases from entries e
        left join catalogue c on c.id=e.manga where e.owner=?
        """,rs -> {
          String k=rs.getString(1);
          seen.put(k,rs.getString(2));originals.put(k,rs.getString(3));
          for(int i=3;i<=5;i++)for(String name:Objects.toString(rs.getString(i),"").split(i==5?"[,\\n]":"\\n")){
            String normalized=fuzzy(name);
            if(!normalized.isBlank()) aliases.computeIfAbsent(normalized,ignore->new HashSet<>()).add(k);
          }
        },owner);
    return lines.stream()
        .map(
            l -> {
              var candidates=aliases.getOrDefault(fuzzy(l.title()),Set.of());
              boolean exact=seen.containsKey(key(l.title()));
              boolean ambiguous=!exact && candidates.size()>1;
              String selected=(!exact && candidates.size()==1)?originals.get(candidates.iterator().next()):l.title();
              String old = seen.putIfAbsent(key(selected), l.chapter());
              return new Preview(
                  l.raw(),
                  selected,
                  l.chapter(),
                  ambiguous || l.review() || l.title().isBlank(),
                  old != null,
                  old,
                  "auto");
            })
        .toList();
  }

  @Transactional
  public long start(long owner, Batch batch) {
    if (batch.rows == null
        || batch.rows.isEmpty()
        || batch.rows.size() > 50000
        || !POLICIES.contains(batch.policy)) throw new IllegalArgumentException("Invalid import");
    db.update(
        "insert into jobs(owner,state,policy,total,credit_today) values(?,'running',?,?,?)",
        owner,
        batch.policy,
        batch.rows.size(),Boolean.TRUE.equals(batch.creditToday));
    long id = db.queryForObject("select last_insert_id()", Long.class);
    db.batchUpdate(
        "insert into items(job,raw_text,title,chapter,decision) values(?,?,?,?,?)",
        batch.rows,
        500,
        (ps, row) -> {
          String decision = row.decision.equals("auto") ? batch.policy : row.decision;
          if (!POLICIES.contains(decision)
              || row.raw.getBytes(StandardCharsets.UTF_8).length > 65000)
            throw new IllegalArgumentException("Invalid row or line too long");
          if (!row.decision.equals("skip")) {
            validate(row.title, row.chapter);
            if (row.review || decision.equals("ask") && row.duplicate)
              throw new IllegalArgumentException("Resolve flagged rows before importing");
          } else decision = "omit";
          ps.setLong(1, id);
          ps.setString(2, row.raw);
          ps.setString(3, decision.equals("omit") ? "" : clean(row.title));
          ps.setString(4, decision.equals("omit") ? "" : clean(row.chapter));
          ps.setString(5, decision);
        });
    return id;
  }

  public List<?> jobs(long owner) {
    return db.queryForList("select * from jobs where owner=? order by id desc limit 100", owner);
  }

  public List<?> details(long owner, long id) {
    return db.queryForList(
        "select i.* from items i join jobs j on i.job=j.id where j.owner=? and j.id=? order by"
            + " i.id",
        owner,
        id);
  }

  @Transactional
  public void control(long owner, long id, String action) {
    String state =
        db.queryForObject(
            "select state from jobs where id=? and owner=? for update", String.class, id, owner);
    String next =
        switch (action) {
          case "pause" -> state.equals("running") ? "paused" : null;
          case "resume" -> state.equals("paused") ? "running" : null;
          case "cancel" -> List.of("running", "paused").contains(state) ? "cancelled" : null;
          case "retry" -> {
            if (!state.equals("done")) yield null;
            int count =
                db.update("update items set result='pending' where job=? and result='failed'", id);
            db.update("update jobs set processed=processed-?,failed=0 where id=?", count, id);
            yield "running";
          }
          case "rollback" -> List.of("done", "cancelled").contains(state) ? "reversing" : null;
          default -> null;
        };
    if (next == null) throw new IllegalArgumentException("Job state changed");
    db.update("update jobs set state=? where id=?", next, id);
  }
}
