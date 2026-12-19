package com.mangavault.auth;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class Appearance {
  final JdbcTemplate db;
  final Owner owner;
  record Choice(String accent) {}

  @GetMapping("/api/account/appearance")
  Choice current(){
    return new Choice(db.queryForObject("select accent from accounts where id=?",String.class,owner.id()));
  }

  @PostMapping("/api/account/appearance")
  Choice change(@RequestBody Choice choice){
    if(choice.accent()==null||!Set.of("violet","ocean","mint","rose","amber","sky").contains(choice.accent()))
      throw new IllegalArgumentException("Choose an accent colour.");
    db.update("update accounts set accent=? where id=?",choice.accent(),owner.id());
    return choice;
  }
}
