package com.mangavault.telegram;

import com.mangavault.auth.Owner;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class LilySettings {
  final JdbcTemplate db;
  final Owner owner;
  final TelegramGateway gateway;

  void event(long id,int slot,String action) {
    db.update("insert into lily_events(owner,slot,action) values(?,?,?)",id,slot,action);
  }

  Map<String,Object> state(long id) {
    var prefs=db.queryForMap("""
        select coalesce(p.alerts,0) alerts,coalesce(p.saved_alerts,0) saved_alerts,coalesce(p.alert_revision,0) alert_revision,coalesce(p.shared_lists,0)+0 shared_lists,coalesce(p.monthly,1)+0 monthly,coalesce(p.blocked,0)+0 blocked
        from accounts a left join lily_preferences p on p.owner=a.id where a.id=?
        """,id);
    prefs.put("state",gateway.state);
    prefs.put("bot",Objects.toString(gateway.username,""));
    var links=db.queryForList("""
        select slot,nickname,connected,last_used,uses,paused+0 paused,last_report,delivery_error+0 delivery_error,
        right(cast(chat_id as char),4) ending from telegram_links where owner=? and chat_id is not null order by slot
        """,id);
    prefs.put("links",links);
    prefs.put("linked",!links.isEmpty());
    prefs.put("tracking",db.queryForList("""
        select e.id,coalesce(c.title,e.title) title,e.chapter,coalesce(c.format,e.edition) format
        from lily_tracking t join entries e on e.id=t.entry_id left join catalogue c on c.id=e.manga
        where e.owner=? order by title
        """,id));
    prefs.put("excluded",db.queryForList("""
        select e.id,coalesce(c.title,e.title) title,e.status from entries e left join catalogue c on c.id=e.manga
        where e.owner=? and e.alerts_excluded order by title,e.id
        """,id));
    prefs.put("events",db.queryForList("select slot,action,created from lily_events where owner=? order by id desc limit 30",id));
    return prefs;
  }

  @GetMapping("/admin/telegram/{id}")
  Map<String,Object> review(@PathVariable long id) { return state(id); }

  record Edit(String action,Integer slot,String name,Integer alerts,Boolean monthly,Long entry,Long expectedRevision) {}

  @PostMapping("/telegram/manage")
  @Transactional
  void manage(@RequestBody Edit edit) { change(owner.id(),edit,false); }

  @PostMapping("/admin/telegram/{id}/manage")
  @Transactional
  void moderate(@PathVariable long id,@RequestBody Edit edit) {
    if (!Set.of("READER","MODERATOR").contains(db.queryForObject("select role from accounts where id=? for update",String.class,id)))
      throw new IllegalArgumentException("Select a reader.");
    change(id,edit,true);
  }

  void change(long id,Edit e,boolean admin) {
    db.queryForObject("select id from accounts where id=? for update",Long.class,id);
    db.update("insert ignore into lily_preferences(owner) values(?)",id);
    if(e.action()==null) throw new IllegalArgumentException("Choose an action.");
    int slot=e.slot()==null?0:e.slot();
    if(slot==0 && Set.of("pause","resume","rename","unlink").contains(e.action()))
      throw new IllegalArgumentException("Select a chat first.");
    if(slot<0 || slot>2) throw new IllegalArgumentException("Choose a valid connection.");
    if(e.expectedRevision()!=null && !e.expectedRevision().equals(db.queryForObject(
        "select alert_revision from lily_preferences where owner=? for update",Long.class,id)))
      throw new IllegalArgumentException("Notification settings changed. Refresh and try again.");
    switch (e.action()) {
      case "block","allow" -> {
        if(!admin) throw new IllegalArgumentException("Administrator access required.");
        db.update("update lily_preferences set blocked=? where owner=?",e.action().equals("block"),id);
        if(e.action().equals("block")) db.update("delete from telegram_links where owner=?",id);
      }
      case "toggle","preferences" -> {
        if(e.alerts()==null) throw new IllegalArgumentException("Choose a list.");
        int current=AlertRules.lock(db,id);
        if(e.action().equals("toggle")) AlertRules.toggle(db,id,current,e.alerts());
        else {
          if(e.monthly()!=null && !e.monthly().equals(db.queryForObject("select monthly from lily_preferences where owner=?",Boolean.class,id))) Topics.requireChat(db,gateway,id);
          if(e.monthly()==null)throw new IllegalArgumentException("Choose recap preference.");
          if(current!=e.alerts()) AlertRules.select(db,id,e.alerts());
          db.update("update lily_preferences set monthly=?,alert_revision=alert_revision+1 where owner=?",e.monthly(),id);
        }
      }
      case "recap" -> {
        Topics.requireChat(db,gateway,id);
        db.update("update lily_preferences set monthly=not monthly where owner=?",id);
      }
      case "exclude","include" -> {
        boolean mute=e.action().equals("exclude");
        if(e.entry()==null || db.update("update entries set alerts_excluded=? where owner=? and id=?",mute,id,e.entry())!=1)
          throw new IllegalArgumentException("Choose a title from this library.");
        if(mute){
          db.update("update lily_inbox set dismissed=true,opened=true where owner=? and entry_id=?",id,e.entry());
          db.update("delete from lily_milestones where owner=? and item=concat('e',?)",id,e.entry());
        }
      }
      case "track","untrack" -> {
        if(e.entry()==null || db.queryForList("select id from entries where id=? and owner=?",Long.class,e.entry(),id).isEmpty())
          throw new IllegalArgumentException("Choose a title from this library.");
        if(e.action().equals("track")) db.update("insert ignore into lily_tracking values(?)",e.entry());
        else db.update("delete from lily_tracking where entry_id=?",e.entry());
      }
      case "pause" -> db.update("update telegram_links set paused=true where owner=? and slot=?",id,slot);
      case "resume" -> db.update("""
          update telegram_links set delivered=greatest(delivered,(select coalesce(max(id),0) from lily_inbox where owner=?)),
            general_through=greatest(general_through,(select coalesce(max(id),0) from notifications where owner=?)),
            paused=false where owner=? and slot=? and paused
          """,id,id,id,slot);
      case "rename" -> {
        String name=Objects.toString(e.name(),"").strip();
        if(name.length()>40) throw new IllegalArgumentException("Use up to 40 characters.");
        db.update("update telegram_links set nickname=? where owner=? and slot=?",name,id,slot);
      }
      case "unlink" -> db.update("delete from telegram_links where owner=? and slot=?",id,slot);
      case "cancel" -> db.update("delete from telegram_links where owner=? and chat_id is null",id);
      case "revoke" -> db.update("delete from telegram_links where owner=?",id);
      default -> throw new IllegalArgumentException("Unknown control.");
    }
    if(!Set.of("toggle","preferences").contains(e.action()))
      db.update("update lily_preferences set alert_revision=alert_revision+1 where owner=?",id);
    event(id,slot,(admin?"Admin · ":"Settings · ")+e.action());
  }
}
