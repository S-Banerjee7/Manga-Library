package com.mangavault.auth;

import com.mangavault.metadata.Catalogue;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin")
@Transactional
class Moderation {
  final JdbcTemplate db;
  final Owner owner;
  final BCryptPasswordEncoder encoder;
  final Catalogue catalogue;

  record Edit(
      String action, String username, String displayName, String password, List<String> badges) {}

  String reader(long id) {
    return db.queryForObject(
        "select username from accounts where role='READER' and id=? for update", String.class, id);
  }

  void log(Long id, String action, String subject) {
    db.update(
        "insert into moderation_log(actor,reader,action,subject) values(?,?,?,?)",
        owner.id(),
        id,
        action,
        subject);
  }

  @GetMapping("/departures")
  Object departures(@RequestParam(defaultValue="0") long focus) {
    return db.queryForList("""
        select id,username,joined_via,joined_on,deleted_on from account_departures
        order by (id=?) desc,id desc limit 100
        """,focus);
  }

  @GetMapping("/log")
  Object log() {
    return db.queryForList(
        "select m.id,m.action,m.subject,m.series,m.created,a.username actor from moderation_log m join"
            + " accounts a on a.id=m.actor union all " +
        "select -s.id,s.action,if(s.flag_id=0,'Source settings',concat('Report #',s.flag_id)),null,s.created,coalesce(a.username,'former staff') " +
        "from staff_events s left join accounts a on a.id=s.actor_id order by created desc,id desc limit 80");
  }

  @GetMapping("/readers/{id}")
  Object activity(@PathVariable long id) {
    db.queryForObject("select id from accounts where id=? and role='READER'", Long.class, id);
    return Map.of(
        "progress",
            db.queryForList(
                """
                select h.id,e.title,e.manga series,h.previous,h.current_label chapter,h.happened,h.undone from history h
                join entries e on h.entry_id=e.id where e.owner=? order by h.id desc limit 30
                """,
                id),
        "library",
            db.queryForList(
                "select id,title,manga series,chapter,status,modified from entries where owner=? order by"
                    + " modified desc limit 30",
                id),
        "comments",
            db.queryForList(
                """
                select p.id,p.body,p.created,p.spoiler,c.id series,coalesce(c.title,e.title) title from comments p
                left join catalogue c on p.topic=concat('series:',c.id)
                left join entries e on e.owner=p.author and e.manga is null and p.topic like 'name:%'
                  and p.topic=concat('name:',sha2(concat(coalesce(e.edition,'null'),'|',e.title_key),256))
                where p.author=? and p.removed=false order by p.id desc limit 30
                """,
                id));
  }

  static String validatedBadges(List<String> badges) {
    if (badges == null || badges.size() > 3)
      throw new IllegalArgumentException("Choose up to three badges.");
    var accepted = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
    for (String raw : badges) {
      String label = Objects.toString(raw, "").strip();
      String normalized =
          java.text.Normalizer.normalize(label, java.text.Normalizer.Form.NFKC)
              .toLowerCase(Locale.ROOT)
              .replaceAll("[^a-z]", "");
      if (!label.matches("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N} _-]{0,23}")
          || normalized.matches(".*(admin|moderator|staff|owner|official).*")
          || !accepted.add(label))
        throw new IllegalArgumentException(
            "Use unique badges of 1–24 letters or numbers. Staff labels are reserved.");
    }
    return String.join(",", accepted);
  }

  @PutMapping("/readers/{id}")
  void update(@PathVariable long id, @RequestBody Edit edit) {
    String old = reader(id);
    String action = Objects.toString(edit.action, "");
    switch (action) {
      case "profile" -> {
        String name = Objects.toString(edit.username, "").strip().toLowerCase(Locale.ROOT);
        if(!old.equals(name))throw new IllegalArgumentException("Usernames are permanent.");
        String display = Objects.toString(edit.displayName, "").strip();
        if (!name.matches("[a-z0-9][a-z0-9._-]{2,39}") || display.length() > 70)
          throw new IllegalArgumentException("Check the username and display name.");
        db.update(
            "update accounts set"
                + " username=?,display_name=?,badges=?,session_version=session_version+? where"
                + " id=?",
            name,
            display,
            validatedBadges(edit.badges),
            old.equals(name) ? 0 : 1,
            id);
      }
      case "reset password" -> {
        Profiles.check(edit.password);
        db.update(
            "update accounts set password_hash=?,session_version=session_version+1 where id=?",
            encoder.encode(edit.password),
            id);
      }
      case "ban", "unban" ->
          db.update(
              "update accounts set banned=?,session_version=session_version+1 where id=?",
              action.equals("ban"),
              id);
      case "mute", "unmute" ->
          db.update("update accounts set muted=? where id=?", action.equals("mute"), id);
      case "sign out" ->
          db.update("update accounts set session_version=session_version+1 where id=?", id);
      case "remove photo" -> db.update("update accounts set avatar=null where id=?", id);
      default -> throw new IllegalArgumentException("Unknown account action.");
    }
    if (Set.of("reset password", "ban", "sign out").contains(action))
      db.update("delete from telegram_links where owner=?", id);
    if(Set.of("reset password","ban").contains(action))
      db.update("delete from access_tokens where account_id=?",id);
    log(id, action, old);
  }

  @DeleteMapping("/readers/{id}/comments/{comment}")
  void moderate(@PathVariable long id, @PathVariable long comment) {
    String name = reader(id);
    if (db.update(
            "update comments set body='',removed=true,spoiler=false where author=? and id=? and"
                + " removed=false",
            id,
            comment)
        != 1) throw new NoSuchElementException();
    log(id, "remove comment", name);
  }

  private void titleAction(long key,String action,String title){
    db.update("insert into moderation_log(actor,action,subject,series) values(?,?,?,?)",owner.id(),action,title,key);
  }

  // Only resolve to the acting account's entry. Never send the other reader's private title to a provider.
  @GetMapping("/title")
  Object resolve(@RequestParam(required=false) Long series,@RequestParam(required=false) String title){
    if(series!=null)return Map.of("series",catalogue.canonical(series));
    if(title==null||title.isBlank()||title.length()>500)throw new IllegalArgumentException();
    var mine=db.queryForList("select id from entries where owner=? and title=? limit 2",Long.class,owner.id(),title);
    if(mine.size()==1)return Map.of("entry",mine.getFirst());
    var found=db.queryForList("select id from catalogue where title=? limit 2",Long.class,title);
    return found.size()==1?Map.of("series",found.getFirst()):Map.of();
  }

  @GetMapping("/bans")
  Object bans() {
    return db.queryForList(
        "select c.id,c.title,c.format,c.cover,b.created from discovery_bans b join catalogue c on"
            + " b.manga=c.id order by b.created desc,c.title");
  }

  @PutMapping("/bans/{id}")
  void ban(@PathVariable long id) {
    long key = catalogue.canonical(id);
    String title =
        db.queryForObject("select title from catalogue where id=? for update", String.class, key);
    db.update(
        "insert into discovery_bans(manga) values(?) on duplicate key update manga=manga", key);
    titleAction(key, "hide from Discover", title);
  }

  @DeleteMapping("/bans/{id}")
  void restore(@PathVariable long id) {
    long key = catalogue.canonical(id);
    String title =
        db.queryForObject("select title from catalogue where id=? for update", String.class, key);
    if (db.update("delete from discovery_bans where manga=?", key) != 1)
      throw new NoSuchElementException();
    titleAction(key, "restore to Discover", title);
  }

  @DeleteMapping("/readers/{id}")
  void deleteReader(@PathVariable long id, @RequestBody Map<String,String> confirmation) {
    String username = reader(id);
    if (id == owner.id() || !username.equals(confirmation.get("username")))
      throw new IllegalArgumentException("Type the reader’s exact username to confirm.");
    purge(id);
    log(null, "delete reader", username);
  }

  void purge(long id){
    db.update("update comments set author=null,removed=true,body='',spoiler=false where author=?", id);
    db.update("update moderation_log set reader=null where reader=?", id);
    db.update("delete i from items i join jobs j on i.job=j.id where j.owner=?", id);
    db.update("delete from jobs where owner=?", id);
    db.update("delete from feedback where owner=?", id);
    db.update("delete f from release_feeds f join entries e on f.feed_key=concat('local:',e.id) where e.owner=?", id);
    db.update("delete from entries where owner=?", id);
    if(db.update("delete from accounts where role<>'ADMIN' and id=?", id)!=1)throw new IllegalStateException();
  }
}
