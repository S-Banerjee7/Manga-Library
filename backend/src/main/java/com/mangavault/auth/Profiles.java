package com.mangavault.auth;

import com.mangavault.library.Pictures;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class Profiles {
  @org.springframework.beans.factory.annotation.Value("${VAULT_MAX_ACCOUNTS:5}")
  void configureCapacity(String value) {
    try {
      maxAccounts = Integer.parseInt(value);
      if (maxAccounts < 1) throw new NumberFormatException();
    } catch (NumberFormatException invalid) {
      throw new IllegalArgumentException("VAULT_MAX_ACCOUNTS must be a positive integer up to 2147483647.");
    }
  }
  private int maxAccounts = 5;
  @org.springframework.beans.factory.annotation.Value("${VAULT_WELCOME:true}")
  private boolean welcome;

  static final int TOUR_EDITION=2;
  record Tour(int step,Integer edition) {}
  @PutMapping("/api/me/welcome")
  void welcome(@RequestBody Tour tour) {
    if (tour.edition!=null && tour.edition!=TOUR_EDITION) throw new IllegalArgumentException("Refresh the tour.");
    if (tour.step < 0 || tour.step > 6) throw new IllegalArgumentException("Invalid welcome step.");
    // A late update from another device cannot restart a finished or skipped tour.
    db.update("update accounts set welcome_step=?,welcome_edition=? where id=? and welcome_step between 0 and 5 and welcome_edition<=?",tour.step,TOUR_EDITION,owner.id(),tour.edition==null?1:tour.edition);
  }

  record Capacity(int limit, long used, long remaining) {}

  @GetMapping("/api/admin/capacity")
  Capacity capacity() {
    long used = db.queryForObject("select count(*) from accounts", Long.class);
    return new Capacity(maxAccounts, used, Math.max(0L, maxAccounts - used));
  }

  final Owner owner;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;

  @GetMapping("/api/me")
  Object details() {
    return db.queryForMap(
        "select if(?,welcome_step,null) welcome_step,welcome_edition,username,reader_zone,display_name,role,avatar,badges,muted,verified_email,tier,email_general+0 email_general,email_chapters,email_retry from accounts where id=?",
        welcome,owner.id());
  }

  record Change(String displayName, String avatar, String password, String current) {}

  static void check(String password) {
    if (password == null
        || password.strip().codePoints().count() < 8
        || password.codePoints().noneMatch(Character::isUpperCase)
        || password.codePoints().noneMatch(Character::isDigit)
        || !java.util.regex.Pattern.compile("[\\p{P}\\p{S}]").matcher(password).find())
      throw new IllegalArgumentException("Use 8 or more characters with an uppercase letter, a number and a symbol.");
    if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new IllegalArgumentException("That password is too long. Try shortening it or using fewer emojis.");
  }

  @PutMapping("/api/me")
  @org.springframework.transaction.annotation.Transactional
  void update(@RequestBody Change c) {
    long id = owner.id();
    String name = Objects.toString(c.displayName, "").strip();
    if (name.length() > 70) throw new IllegalArgumentException("Use a shorter display name.");
    String hash = null;
    if (c.password != null && !c.password.isEmpty()) {
      check(c.password);
      if (!encoder.matches(
          Objects.toString(c.current, ""),
          db.queryForObject("select password_hash from accounts where id=?", String.class, id)))
        throw new IllegalArgumentException("Check your current password.");
      hash = encoder.encode(c.password);
    }
    db.update(
        "update accounts set display_name=?,avatar=?,password_hash=coalesce(?,password_hash) where"
            + " id=?",
        name,
        Pictures.clean(c.avatar),
        hash,
        id);
    if (hash != null) db.update("delete from trusted_device where owner=?",id);
    if (hash != null) db.update("delete from access_tokens where account_id=?",id);
    if (hash != null) db.update("delete from telegram_links where owner=?",id);
  }

  boolean full() {
    return capacity().remaining() == 0;
  }

  void checkCapacity(){
    if(full())throw new IllegalArgumentException("Account limit reached. Please try again later.");
  }

  record Create(String username, String password) {}

  @PostMapping("/api/admin/readers")
  @org.springframework.transaction.annotation.Transactional
  void create(@RequestBody Create req) {
    String name = Objects.toString(req.username, "").strip().toLowerCase(Locale.ROOT);
    if (!name.matches("[a-z0-9][a-z0-9._-]{2,39}"))
      throw new IllegalArgumentException("Username must start with a letter or number. Use 3–40 English letters, numbers, dots, dashes or underscores. No spaces.");
    check(req.password);
    String hash = encoder.encode(req.password);
    // Serialize account creation across admins, including concurrent submissions at the cap.
    db.queryForObject("select id from accounts where role='ADMIN' order by id limit 1 for update",
        Long.class);
    if (db.queryForObject("select count(*) from accounts where username=?", Long.class, name) > 0)
      throw new IllegalArgumentException("Username already taken. Choose another username.");
    // A registration may already have a repeatable-read snapshot. Locking reads
    // see committed rows even if that snapshot predates a competing signup.
    if (db.queryForList("select id from accounts order by id for update",Long.class).size() >= maxAccounts)
      throw new IllegalArgumentException("Account limit reached. Please try again later.");
    db.update("insert into accounts(username,password_hash,role,joined_via,joined_on,welcome_step) values(?,?,'READER','manual',now(6),?)", name, hash,welcome ? 0 : null);
  }

  @GetMapping("/api/admin/readers")
  Object readers() {
    return db.queryForList(
"""
select a.id,a.username,a.display_name,a.role,a.banned,a.muted,a.badges,a.last_login,a.joined_via,a.joined_on,a.verified_email,
 (select count(*) from telegram_links where owner=a.id and chat_id is not null) chats,
 (select count(*) from entries where owner=a.id) titles,
 (select count(*) from comments where author=a.id and removed=false) posts,
 (select max(last_read) from entries where owner=a.id) last_read
from accounts a order by a.joined_on desc,a.id desc
""");
  }
}
