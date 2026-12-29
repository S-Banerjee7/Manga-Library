package com.mangavault.library;

import com.mangavault.auth.Owner;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/collections")
@Transactional
public class Shelves {
  final Owner owner;
  final JdbcTemplate db;
  public record Change(String action, String name, String next, List<Long> ids) {}

  public static Set<String> names(Object raw) {
    var out = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
    for (String name : Objects.toString(raw, "").split(","))
      if (!name.isBlank()) out.add(name.strip());
    return out;
  }

  @GetMapping
  Map<String,Integer> counts() {
    long user = owner.id();
    var out = new TreeMap<String,Integer>(String.CASE_INSENSITIVE_ORDER);
    for (String name : db.queryForList("select name from collection_names where owner=?", String.class, user))
      out.put(name,0);
    for (var row : db.queryForList("select shelves from entries where owner=? and shelves is not null", user))
      for (String name : names(row.get("shelves"))) out.merge(name,1,Integer::sum);
    return out;
  }

  private String valid(String raw) {
    String name = Objects.toString(raw,"").strip();
    if (name.isBlank() || name.contains(",") || name.length()>100)
      throw new IllegalArgumentException("Use 1–100 characters without commas.");
    return name;
  }

  @PostMapping
  public void write(@RequestBody Change c) {
    long user = owner.id();
    String name = valid(c.name);
    db.queryForObject("select id from accounts where id=? for update",Long.class,user);
    var current = counts();
    boolean create = "create".equals(c.action), rename = "rename".equals(c.action);
    boolean remove = "remove".equals(c.action), add = "add".equals(c.action);
    if (!create && !rename && !remove && !add && !"delete".equals(c.action))
      throw new IllegalArgumentException("Invalid action.");
    String next = rename ? valid(c.next) : name;
    if (!create && !current.containsKey(name)) throw new IllegalArgumentException("Refresh collections.");
    if ((create || rename) && current.containsKey(next) && (create || !name.equalsIgnoreCase(next)))
      throw new IllegalArgumentException("This collection already exists.");
    if (rename || "delete".equals(c.action))
      db.update("delete from collection_names where owner=? and name=?",user,name);
    if (!"delete".equals(c.action))
      db.update("insert into collection_names(owner,name) values(?,?) on duplicate key update name=name",user,next);
    if (create) {
      if (c.ids == null || c.ids.isEmpty()) return;
      add = true; // Create and attach in the same transaction, including ownership checks.
    }
    List<Map<String,Object>> rows;
    if (add || remove) {
      if (c.ids == null || c.ids.isEmpty() || c.ids.size()>100)
        throw new IllegalArgumentException("Select 1–100 titles.");
      var args = new ArrayList<Object>();
      args.add(user);
      args.addAll(c.ids);
      rows = db.queryForList("select id,shelves from entries where owner=? and id in ("
          + String.join(",",Collections.nCopies(c.ids.size(),"?")) + ") order by id for update",args.toArray());
      if (rows.size()!=c.ids.size()) throw new IllegalArgumentException("Refresh titles.");
    } else rows = db.queryForList("select id,shelves from entries where owner=? and shelves is not null order by id for update",user);
    for (var row : rows) {
      var values = names(row.get("shelves"));
      if (!(add ? values.add(name) : values.remove(name))) continue;
      if (rename) values.add(next);
      db.update("update entries set shelves=?,revision=revision+1,modified=now(6) where id=? and owner=?",
          String.join(", ",values),row.get("id"),user);
    }
  }
}
