package com.mangavault.library;

import com.mangavault.auth.Owner;
import com.mangavault.importer.Parser;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@Service
@RequiredArgsConstructor
public class Labels {
  final JdbcTemplate db;
  final Library library;

  public record Change(long revision, String kind, List<String> values, boolean reset) {}

  public record Rename(String kind, String from, String to, int count) {}

  public record Term(String name, int count) {}

  private static String column(String kind) {
    return switch (Objects.toString(kind, "")) {
      case "genres" -> "genre_override";
      case "tags" -> "tag_override";
      default -> throw new IllegalArgumentException("Choose genres or tags.");
    };
  }

  static String valid(String name) {
    String value = Parser.clean(name);
    if (value.isEmpty() || value.length() > 150 || value.contains(",") || value.indexOf(0) >= 0)
      throw new IllegalArgumentException("Use 1–150 characters per label without commas.");
    return value;
  }

  static List<String> split(String text) {
    return Arrays.stream(Objects.toString(text, "").split(","))
        .map(Parser::clean)
        .filter(s -> !s.isEmpty())
        .toList();
  }

  public static String restoreValue(String s) {
    return s == null ? null : join(split(s));
  }

  public static String join(List<String> labels) {
    if (labels == null || labels.size() > 180)
      throw new IllegalArgumentException("Use at most 180 labels.");
    var values = new LinkedHashMap<String, String>();
    for (String name : labels) {
      String v = valid(name);
      values.putIfAbsent(Parser.key(v), v);
    }
    String joined = String.join(", ", values.values());
    if (joined.length() > 15000) throw new IllegalArgumentException("Too many long labels.");
    return joined;
  }

  public Map<String, List<Term>> index(long owner) {
    var genres = new TreeMap<String, Integer>(String.CASE_INSENSITIVE_ORDER);
    var tags = new TreeMap<String, Integer>(String.CASE_INSENSITIVE_ORDER);
    db.query(
        "select genres,tags from library_labels where owner=?",
        rs -> {
          count(genres, rs.getString(1));
          count(tags, rs.getString(2));
        },
        owner);
    return Map.of("genres", terms(genres), "tags", terms(tags));
  }

  private void count(Map<String, Integer> tally, String text) {
    var seen = new HashSet<String>();
    for (String value : split(text))
      if (seen.add(Parser.key(value))) tally.merge(value, 1, Integer::sum);
  }

  private List<Term> terms(Map<String, Integer> tally) {
    return tally.entrySet().stream()
        .map(e -> new Term(e.getKey(), e.getValue()))
        .sorted(Comparator.comparingInt(Term::count).reversed())
        .toList();
  }

  @Transactional
  public void edit(long owner, long id, Change change) {
    String col = column(change.kind);
    library.lock(owner, id, change.revision);
    if (!change.reset && change.kind.equals("genres") && join(change.values).contains(","))
      throw new IllegalArgumentException("Select one genre. Add other labels as tags.");
    write(owner, id, col, change.reset ? null : join(change.values));
  }

  private void write(long owner, long id, String col, String labels) {
    db.update(
        "update entries set "
            + col
            + "=?,revision=revision+1,modified=now(6) where id=? and owner=?",
        labels,
        id,
        owner);
  }

  @Transactional
  public int rename(long owner, Rename change) {
    String col = column(change.kind);
    String from = Parser.key(valid(change.from));
    String to = change.to == null ? null : valid(change.to);
    var rows =
        db.queryForList(
            "select e.id,l."
                + change.kind
                + " labels from entries e join library_labels l on l.entry_id=e.id where e.owner=?"
                + " and find_in_set(?,replace(l."
                + change.kind
                + ",', ',','))>0 order by e.id for update",
            owner,
            change.from);
    if (rows.size() != change.count || rows.isEmpty()) throw new IllegalStateException();
    for (var r : rows) {
      var labels = new ArrayList<String>();
      for (String s : split((String) r.get("labels"))) {
        if (!Parser.key(s).equals(from)) labels.add(s);
        else if (to != null) labels.add(to);
      }
      write(owner, (long) r.get("id"), col, join(labels));
    }
    return rows.size();
  }
}

@RestController
@RequiredArgsConstructor
class LabelsApi {
  final Owner owner;
  final Labels labels;

  @GetMapping("/api/labels")
  Object index() {
    return labels.index(owner.id());
  }

  @PutMapping("/api/library/{id}/labels")
  void edit(@PathVariable long id, @RequestBody Labels.Change change) {
    labels.edit(owner.id(), id, change);
  }

  @PutMapping("/api/labels")
  int rename(@RequestBody Labels.Rename change) {
    return labels.rename(owner.id(), change);
  }
}
