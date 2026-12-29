package com.mangavault.library;

import com.mangavault.auth.Owner;
import com.mangavault.metadata.Catalogue;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/comments/{series}")
@RequiredArgsConstructor
@Transactional
public class Discussion {
  final Owner owner;
  final Library library;
  final Catalogue catalogue;
  final JdbcTemplate db;

  public record Message(String body, boolean spoiler, Long parent) {}

  String topic(long series, Long entry) {
    if (series != 0) {
      long id = catalogue.canonical(series);
      db.queryForObject("select id from catalogue where id=?", Long.class, id);
      return "series:" + id;
    }
    if (entry == null) throw new IllegalArgumentException("Select a library title.");
    var row = library.one(owner.id(), entry);
    if (row.get("manga") != null) throw new IllegalStateException();
    return "name:" + hash(row.get("edition") + "|" + row.get("title_key"));
  }

  String hash(String key) {
    try {
      return java.util.HexFormat.of()
          .formatHex(
              java.security.MessageDigest.getInstance("SHA-256")
                  .digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  boolean admin(long id) {
    return "ADMIN"
        .equals(db.queryForObject("select role from accounts where id=?", String.class, id));
  }

  String validate(Message m) {
    String body = Objects.toString(m.body, "").strip();
    if (body.isBlank() || body.length() > 2000)
      throw new IllegalArgumentException("Write between 1 and 2,000 characters.");
    return body;
  }

  @GetMapping
  Object list(
      @PathVariable long series,
      @RequestParam(required = false) Long entry,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(required = false) Long focus) {
    long uid = owner.id();
    String key = topic(series, entry);
    if(focus!=null) {
      Long root=db.queryForObject("select coalesce(parent,id) from comments where topic=? and id=?",Long.class,key,focus);
      page=db.queryForObject("select count(*) from comments where topic=? and parent is null and id>?",Integer.class,key,root)/20;
    }
    if (page < 0) throw new IllegalArgumentException("Invalid page");
    var rows =
        db.queryForList(
            """
            select c.id,c.parent,coalesce(c.reply_to,c.parent) reply_to,c.body,c.spoiler,c.removed,c.created,c.edited,
            if(c.removed,null,coalesce(if(instr(a.display_name,'@')>0,null,nullif(nullif(trim(a.display_name),''),a.username)),concat('Reader ',a.id))) name,
            if(c.removed,null,a.role) author_role,if(c.removed,null,a.badges) badges,c.author=? mine
            from (select id from comments where topic=? and parent is null order by id desc limit 20 offset ?) roots
            join comments c on (c.id=roots.id or c.parent=roots.id)
            left join accounts a on a.id=c.author where c.topic=?
            order by roots.id desc,c.id
            """,
            uid,
            key,
            page * 20L,
            key);
    return Map.of(
        "rows",
        rows,
        "admin",
        admin(uid),
        "page",page,
        "threads",
        db.queryForObject(
            "select count(*) from comments where topic=? and parent is null", Long.class, key));
  }

  void checkPosting() {
    if (db.queryForObject("select muted from accounts where id=?", Boolean.class, owner.id()))
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.FORBIDDEN, "Posting is paused.");
  }

  @PostMapping
  long post(
      @PathVariable long series,
      @RequestParam(required = false) Long entry,
      @RequestBody Message message) {
    checkPosting();
    String key = topic(series, entry);
    long uid = owner.id();
    Long root=null;
    if (message.parent != null) {
      root=db.queryForObject(
          "select coalesce(parent,id) from comments where id=? and topic=? and removed=false for"
              + " update",
          Long.class,
          message.parent,
          key);
    }
    if (db.queryForObject(
            "select count(*) from comments where author=? and"
                + " created>timestampadd(minute,-1,now())",
            Long.class,
            uid)
        >= 15) throw new IllegalArgumentException("Take a short break before posting again.");
    db.update(
        "insert into comments(topic,author,parent,reply_to,body,spoiler) values(?,?,?,?,?,?)",
        key,
        uid,
        root,
        message.parent,
        validate(message),
        message.spoiler);
    long sent=db.queryForObject("select last_insert_id()", Long.class);
    if(message.parent!=null)db.update("""
      insert into notifications(owner,topic,message,target,reply_id,reply_series)
      select c.author,64,concat(coalesce(if(instr(a.display_name,'@')>0,null,nullif(nullif(trim(a.display_name),''),a.username)),concat('Reader ',a.id)),
        ' replied to your comment on ',left(coalesce(k.title,e.title,'a shared title'),100)),
        e.id,?,k.id
      from comments c join accounts a on a.id=?
      left join catalogue k on c.topic=concat('series:',k.id) and k.id=?
      left join entries e on e.owner=c.author and (e.manga=k.id or
        (e.manga is null and concat('name:',sha2(concat(coalesce(e.edition,'null'),'|',e.title_key),256))=c.topic))
      where c.id=? and c.author<>? and (e.id is not null or k.id is not null)
        and (e.id is null or e.status<>'Dropped') order by e.id limit 1
      """,sent,uid,series==0?0:Long.parseLong(key.substring(7)),message.parent,uid);
    return sent;
  }

  @PutMapping("/{id}")
  void edit(
      @PathVariable long series,
      @PathVariable long id,
      @RequestParam(required = false) Long entry,
      @RequestBody Message message) {
    checkPosting();
    if (db.update(
            "update comments set body=?,spoiler=?,edited=now(6) where id=? and topic=? and author=?"
                + " and removed=false",
            validate(message),
            message.spoiler,
            id,
            topic(series, entry),
            owner.id())
        != 1) throw new NoSuchElementException();
  }

  @DeleteMapping("/{id}")
  void remove(
      @PathVariable long series,
      @PathVariable long id,
      @RequestParam(required = false) Long entry) {
    long uid = owner.id();
    if (db.update(
            "update comments set body='',removed=true,spoiler=false where id=? and topic=? and"
                + " (author=? or ?) and removed=false",
            id,
            topic(series, entry),
            uid,
            admin(uid))
        != 1) throw new NoSuchElementException();
  }
}
