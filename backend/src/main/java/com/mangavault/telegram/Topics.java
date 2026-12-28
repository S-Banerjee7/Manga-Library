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
  final TelegramGateway gateway;
  static final int YEAR=32, ALL=127, CHAPTERS=128;
  record Change(String channel,int bit,boolean enabled,Long expectedRevision){}

  static boolean active(JdbcTemplate db,TelegramGateway gateway,long id){
    return "ready".equals(gateway.state) && db.queryForObject("""
        select exists(select 1 from telegram_links l join accounts a on a.id=l.owner
          left join lily_preferences p on l.owner=p.owner where l.owner=? and l.chat_id is not null
          and not l.paused and not a.banned and coalesce(p.blocked,0)=0)
        """,Boolean.class,id);
  }

  static void requireChat(JdbcTemplate db,TelegramGateway gateway,long id){
    if(!active(db,gateway,id))throw new IllegalArgumentException("Connect or resume Telegram first.");
  }

  @GetMapping
  Object get(){
    long id=owner.id();
    var result=db.queryForMap("""
        select mail_topics,chat_topics,verified_email is not null as linked,
        email_general+0 mail_general,email_chapters<>'off' mail_chapters,
        general_lily+0 chat_general,chat_chapters+0 chat_chapters,
        coalesce(p.monthly,1)+0 monthly,coalesce(p.alert_revision,0) revision
        from accounts a left join lily_preferences p on a.id=p.owner where a.id=?
        """,id);
    result.put("chat_ready",active(db,gateway,id));
    result.put("mail_ready",mail.ready() && db.queryForObject(
        "select verified_email is not null and not banned from accounts where id=?",Boolean.class,id));
    return result;
  }

  static void chapters(JdbcTemplate db,long id,boolean enabled){
    db.update("""
        update telegram_links set delivered=greatest(delivered,
        (select coalesce(max(id),0) from lily_inbox where owner=?)) where owner=?
        """,id,id);
    db.update("update accounts set chat_chapters=? where id=?",enabled,id);
  }

  @PostMapping
  @Transactional
  void change(@RequestBody Change change){
    boolean email="mail".equals(change.channel);
    int bit=change.bit;
    if((!email && !"chat".equals(change.channel)) || !Set.of(1,2,4,8,16,YEAR,64,ALL,CHAPTERS).contains(bit)
        || (bit==CHAPTERS && email)) throw new IllegalArgumentException("Choose a notification type.");
    long id=owner.id();
    AlertRules.lock(db,id);
    if(email){
      if(!mail.ready() || !db.queryForObject("select verified_email is not null and not banned from accounts where id=?",Boolean.class,id))
        throw new IllegalArgumentException("Verify your Gmail first.");
    }else requireChat(db,gateway,id);
    if((bit==ALL && change.expectedRevision==null) || (change.expectedRevision!=null &&
        !change.expectedRevision.equals(db.queryForObject("select alert_revision from lily_preferences where owner=?",Long.class,id))))
      throw new IllegalArgumentException("Preferences changed. Refresh and try again.");
    boolean on=change.enabled;
    if(bit==ALL){
      var zone=ReaderTime.zone(db,id);
      if(email){
        db.update("""
            update accounts set email_general=?,email_chapters=if(?,'tracked','off'),
            email_notice_id=(select coalesce(max(id),0) from notifications where owner=?),
            email_release_id=(select coalesce(max(id),0) from lily_inbox where owner=?)
            where id=?
            """,on,on,id,id,id);
      }else{
        db.update("update accounts set general_lily=? where id=?",on,id);
        db.update("update lily_preferences set monthly=? where owner=?",on,id);
        db.update("""
            update telegram_links set last_report=?,general_through=
            (select coalesce(max(id),0) from notifications where owner=?) where owner=?
            """,YearMonth.now(zone).minusMonths(1).toString(),id,id);
      }
    }
    if(!email && (bit==ALL||bit==CHAPTERS))chapters(db,id,on);
    if(bit!=CHAPTERS){
      String field=email?"mail_topics":"chat_topics";
      db.update("update accounts set "+field+"=("+field+" & ~?) | ? where id=?",bit,on?bit:0,id);
      if((bit&YEAR)!=0){
        int prior=Year.now(ReaderTime.zone(db,id)).getValue()-1;
        db.update(email?"update accounts set mail_year=greatest(mail_year,?) where id=?":"update telegram_links set chat_year=greatest(chat_year,?) where owner=?",prior,id);
      }
      db.update("update notifications set "+(email?"mail_ok":"chat_ok")+"=false where owner=? and (topic & ?)<>0",id,bit);
    }
    db.update("update lily_preferences set alert_revision=alert_revision+1 where owner=?",id);
  }
}
