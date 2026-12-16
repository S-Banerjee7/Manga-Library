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
  final Owner owner;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;

  @GetMapping("/api/me")
  Object details() {
    return db.queryForMap(
        "select username,display_name,role,avatar,badges,muted from accounts where id=?",
        owner.id());
  }

  record Change(String displayName, String avatar, String password, String current) {}

  static void check(String password) {
    if (password == null
        || password.strip().length() < 14
        || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new IllegalArgumentException("Use at least 14 characters and at most 72 bytes.");
  }

  @PutMapping("/api/me")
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
  }

  record Create(String username, String password) {}

  @PostMapping("/api/admin/readers")
  void create(@RequestBody Create req) {
    String name = Objects.toString(req.username, "").strip().toLowerCase(Locale.ROOT);
    if (!name.matches("[a-z0-9][a-z0-9._-]{2,39}"))
      throw new IllegalArgumentException("Use 3–40 letters, numbers, dots, dashes or underscores.");
    check(req.password);
    db.update(
        "insert into accounts(username,password_hash,role) values(?,?,'READER')",
        name,
        encoder.encode(req.password));
  }

  @GetMapping("/api/admin/readers")
  Object readers() {
    return db.queryForList(
"""
select a.id,a.username,a.display_name,a.role,a.banned,a.muted,a.badges,a.last_login,
 (select count(*) from entries where owner=a.id) titles,
 (select count(*) from comments where author=a.id and removed=false) posts,
 (select max(last_read) from entries where owner=a.id) last_read
from accounts a order by a.role,a.username
""");
  }
}
