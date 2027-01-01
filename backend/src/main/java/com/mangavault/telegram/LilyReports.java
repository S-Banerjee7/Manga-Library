package com.mangavault.telegram;

import com.mangavault.auth.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/lily/reports")
@RequiredArgsConstructor
public class LilyReports {
  final JdbcTemplate db;
  final Owner owner;
  public record ReportSettings(boolean enabled,int hour,long revision,boolean confirmed){}
  public record HealthDay(String day,String created,int connected,int paused,int faults,int queued,int uncertain,int fileErrors){}
  public record HealthReports(boolean enabled,int hour,long revision,String zone,List<HealthDay> days){}
  @GetMapping
  public HealthReports reports(){
    long id=owner.id();
    var days=db.query("""
        select * from lily_reports where owner=? order by report_day desc limit 30
        """,(r,i)->new HealthDay(r.getString("report_day"),r.getString("created"),r.getInt("connected"),r.getInt("paused"),
        r.getInt("faults"),r.getInt("queued"),r.getInt("uncertain"),r.getInt("file_errors")),id);
    String zone=ReaderTime.zone(db,id).getId();
    return db.query("select enabled,hour_local,revision from lily_report_settings where owner=?",
        (r,i)->new HealthReports(r.getBoolean(1),r.getInt(2),r.getLong(3),zone,days),id)
        .stream().findFirst().orElse(new HealthReports(false,9,0,zone,days));
  }
  @PostMapping
  @Transactional
  public void save(@RequestBody ReportSettings s){
    if(!s.confirmed||s.hour<0||s.hour>23)throw new IllegalArgumentException("Confirm a time from 0 to 23.");
    long id=owner.id();
    db.update("insert ignore into lily_report_settings values(?,false,9,0)",id);
    if(db.update("update lily_report_settings set enabled=?,hour_local=?,revision=revision+1 where owner=? and revision=?",
        s.enabled,s.hour,id,s.revision)!=1)throw new IllegalArgumentException("Refresh the report settings.");
    db.update("insert into moderation_log(actor,action,subject) values(?,'Lily report',?)",id,s.enabled?"Daily at "+s.hour:"Off");
  }
  @Scheduled(initialDelay=75000,fixedDelay=600000)
  public void collect(){collectAt(Instant.now());}
  public void collectAt(Instant instant){
    db.update("delete from lily_reports where created<utc_timestamp()-interval 32 day limit 50");
    long cursor=0;
    while(true){
      var page=db.queryForList("""
        select s.owner from lily_report_settings s join accounts a on a.id=s.owner
        where s.enabled and a.role='ADMIN' and not a.banned and s.owner>? order by s.owner limit 64
        """,Long.class,cursor);
      if(page.isEmpty())return;
      for(long id:page)collectFor(instant,id);
      cursor=page.getLast();
    }
  }
  private void collectFor(Instant instant,long id){
      var now=instant.atZone(ReaderTime.zone(db,id));
      db.update("""
          insert into lily_reports
          select s.owner,?,utc_timestamp(),
            (select count(*) from telegram_links),(select count(*) from telegram_links where paused),
            (select count(*) from telegram_links where delivery_error),
            (select count(*) from reading_delivery where channel='Telegram' and state in ('Queued','Retry')),
            (select count(*) from reading_delivery where channel='Telegram' and state='Uncertain'),
            (select count(*) from lily_feature_events where actor is null and created>=utc_timestamp()-interval 1 day)
          from lily_report_settings s join accounts a on a.id=s.owner
          where s.owner=? and s.enabled and a.role='ADMIN' and not a.banned and s.hour_local<=?
          on duplicate key update created=lily_reports.created
          """,now.toLocalDate(),id,now.getHour());
  }
}
