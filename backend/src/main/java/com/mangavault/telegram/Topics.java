package com.mangavault.telegram;

import com.mangavault.auth.ReaderTime;

import com.mangavault.auth.Owner;
import com.mangavault.auth.Mail;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/account/topics")
class Topics {
  final JdbcTemplate db;
  final Owner owner;
  final Mail mail;
  static final int YEAR=32;
  record Change(String channel,int bit,boolean enabled){}
  @GetMapping
  Object get(){
    return db.queryForMap("select mail_topics,chat_topics,verified_email is not null as linked from accounts where id=?",owner.id());
  }
  @PostMapping
  @Transactional
  void change(@RequestBody Change change){
    if(!Set.of("mail","chat").contains(change.channel)||!Set.of(1,2,4,8,16,32,64).contains(change.bit))
      throw new IllegalArgumentException("Choose a notification type.");
    boolean email="mail".equals(change.channel);
    if(email&&change.enabled&&!mail.ready())throw new IllegalArgumentException("Email is unavailable.");
    String field=email?"mail_topics":"chat_topics";
    long id=owner.id();
    db.queryForObject("select id from accounts where id=? for update",Long.class,id);
    if(db.update("update accounts set "+field+"=("+field+" & ~?) | ? where id=?"+(email&&change.enabled?" and verified_email is not null":""),
        change.bit,change.enabled?change.bit:0,id)!=1)throw new IllegalArgumentException("Verify your Gmail first.");
    if(change.bit==YEAR){
      int prior=Year.now(ReaderTime.zone(db,id)).getValue()-1;
      db.update(email?"update accounts set mail_year=greatest(mail_year,?) where id=?":"update telegram_links set chat_year=greatest(chat_year,?) where owner=?",prior,id);
    }else{
      db.update("update notifications set "+(email?"mail_ok":"chat_ok")+"=false where owner=? and topic=?",id,change.bit);
    }
  }
}
