package com.mangavault.telegram;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** The channel ceiling, individual administrator cap and reader choice intersect. */
@Component
class DeliveryPolicy {
  enum Channel { Website, Telegram, Email }
  enum Kind {
    Chapter("New chapters"), Threshold("Unread chapters waiting"), Season("Season complete"),
    Series("Series complete"), Translation("Translation resumed"), Alternate("Another reading source"),
    Reminder("Your reading reminder"), Milestone("Reading milestone"), Digest("Your reading digest");
    final String title;
    Kind(String title){this.title=title;}
  }
  record Rules(Set<Kind> types,boolean instant,boolean bundles,boolean scheduled,int threshold,
               String frequency,String time,String quietFrom,String quietTo) {
    void validate(){
      if(types==null||types.contains(Kind.Digest)||threshold<1||threshold>1000||
          !List.of("Daily","Weekly","Twice daily").contains(frequency))throw invalid();
      for(String hour:List.of(time,quietFrom,quietTo))
        if(!hour.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]"))throw invalid();
    }
    Instant outsideQuiet(Instant now,ZoneId zone){
      var local=now.atZone(zone);
      var t=local.toLocalTime();
      var start=LocalTime.parse(quietFrom);
      var end=LocalTime.parse(quietTo);
      if(start.equals(end))return now;
      boolean late=!t.isBefore(start);
      if(start.isBefore(end)?late&&t.isBefore(end):late||t.isBefore(end)){
        var day=local.toLocalDate().plusDays(start.isAfter(end)&&late?1:0);
        return day.atTime(end).atZone(zone).withLaterOffsetAtOverlap().toInstant();
      }
      return now;
    }
    Instant slot(Instant created,ZoneId zone){
      var t=created.atZone(zone);
      var day=t.toLocalDate();
      if(frequency.equals("Weekly"))day=day.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
      var slot=day.atTime(LocalTime.parse(time));
      if(frequency.equals("Twice daily")){
        slot=slot.minusHours(12);
        while(slot.atZone(zone).toInstant().isBefore(created))slot=slot.plusHours(12);
      }else if(slot.atZone(zone).toInstant().isBefore(created))slot=slot.plusDays(frequency.equals("Weekly")?7:1);
      return slot.atZone(zone).toInstant();
    }
  }
  record SystemRules(boolean enabled,Set<Kind> types,int attempts,int retryMinutes,int groupSize,
                     int cooldownHours,boolean prioritize){
    void validate(){
      if(types==null||types.contains(Kind.Digest)||attempts<1||attempts>8||retryMinutes<1||retryMinutes>1440
         ||groupSize<1||groupSize>12||cooldownHours<0||cooldownHours>168)throw invalid();
    }
  }
  record Effective(SystemRules system,Rules channel,Rules cap,Rules choice) {
    boolean bundle(){return choice.scheduled||cap.scheduled||channel.scheduled||!choice.instant||!channel.instant||!cap.instant;}
    int threshold(){return Math.max(choice.threshold,Math.max(channel.threshold,cap.threshold));}
    boolean allows(Kind kind){
      return system.enabled&&system.types.contains(kind)&&channel.types.contains(kind)&&cap.types.contains(kind)
        &&choice.types.contains(kind)&&(bundle()?channel.bundles&&cap.bundles&&choice.bundles:
          channel.instant&&cap.instant&&choice.instant);
    }
    Optional<Instant> due(Instant created,Instant earliest,ZoneId zone){
      var at=bundle()?choice.slot(created,zone):created;
      if(at.isBefore(earliest))at=earliest;
      for(int i=0;i<12;i++){
        var next=choice.outsideQuiet(cap.outsideQuiet(channel.outsideQuiet(at,zone),zone),zone);
        if(next.equals(at))return Optional.of(next);
        at=next;
      }
      return Optional.empty();
    }
  }
  static IllegalArgumentException invalid(){return new IllegalArgumentException("Check notification settings.");}
  static final Set<Kind> ALL=EnumSet.complementOf(EnumSet.of(Kind.Digest));
  static final Rules OPEN=new Rules(ALL,true,true,false,1,"Daily","18:00","00:00","00:00");
  static final Rules DEFAULT=new Rules(Set.of(Kind.Chapter,Kind.Series),true,true,false,5,"Daily","18:00","00:00","00:00");
  static final SystemRules BASE=new SystemRules(true,ALL,3,15,8,24,true);
  final JdbcTemplate db;
  final ObjectMapper json;
  DeliveryPolicy(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}
  record Saved<T>(long revision,T value){}
  <T> Saved<T> read(String name,T fallback,Class<T> type){
    var rows=db.query("select revision,value_json from delivery_settings where name=?",
        (r,i)->new Saved<>(r.getLong(1),json.readValue(r.getString(2),type)),name);
    return rows.isEmpty()?new Saved<>(0,fallback):rows.getFirst();
  }
  void write(String name,long revision,Object value,Long owner){
    String body=json.writeValueAsString(value);
    if(revision<0||body.length()>4000)throw invalid();
    int count=revision==0?db.update("insert ignore into delivery_settings(name,value_json,reader) values(?,?,?)",name,body,owner):
      db.update("update delivery_settings set revision=revision+1,value_json=? where name=? and revision=?",body,name,revision);
    if(count!=1)throw new IllegalArgumentException("Settings changed. Refresh first.");
  }
  Saved<SystemRules> global(){return read("system",BASE,SystemRules.class);}
  Saved<Rules> rules(String name,Rules fallback){return read(name,fallback,Rules.class);}
  Effective effective(long owner,Channel c){
    return new Effective(global().value,rules("channel:"+c,OPEN).value,rules("cap:"+c+":"+owner,OPEN).value,
      rules("reader:"+c+":"+owner,rules("default:"+c,DEFAULT).value).value);
  }
}
