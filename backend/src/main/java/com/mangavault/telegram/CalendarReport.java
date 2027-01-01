package com.mangavault.telegram;

import com.mangavault.auth.ReaderTime;

import com.mangavault.auth.Owner;
import com.mangavault.metadata.Releases;
import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class CalendarReport {
  final JdbcTemplate db;
  final Owner owner;

  record Period(String name, LocalDate start, LocalDate prior) {}
  record Board(String name, LocalDate start, LocalDate prior, BigDecimal current, BigDecimal previous,
               LocalDate through,LocalDate priorThrough,LocalDate priorEnd,BigDecimal fullPrevious) {}
  public static LocalDate comparableEnd(LocalDate start,LocalDate prior,LocalDate today) {
    long elapsed=java.time.temporal.ChronoUnit.DAYS.between(start,today);
    LocalDate last=start.minusDays(1);
    LocalDate comparable=prior.plusDays(elapsed);
    return comparable.isAfter(last)?last:comparable;
  }
  static List<Period> periods(LocalDate day){
    var monday=day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    var month=day.withDayOfMonth(1);
    var year=day.withDayOfYear(1);
    return List.of(new Period("Week",monday,monday.minusWeeks(1)),
        new Period("Month",month,month.minusMonths(1)),new Period("Year",year,year.minusYears(1)));
  }
  static class Totals {
    BigDecimal gain=BigDecimal.ZERO;
    int edits;
    final Set<LocalDate> days=new HashSet<>();
    final Set<Long> titles=new HashSet<>();
    final Map<Month,BigDecimal> months=new EnumMap<>(Month.class);
    final Map<Long,BigDecimal> amounts=new HashMap<>();
    final Map<Long,String> names=new HashMap<>();
    void add(LocalDate date,long id,String name,BigDecimal delta){
      edits++;
      days.add(date);
      titles.add(id);
      gain=gain.add(delta);
      months.merge(date.getMonth(),delta,BigDecimal::add);
      amounts.merge(id,delta,BigDecimal::add);
      names.put(id,name);
    }
  }
  record Comparison(Period period,Totals now,Totals before,Totals full,LocalDate through,LocalDate priorThrough){
    Comparison(Period period,Totals now,Totals before) {
      this(period,now,before,before,period.start,period.start.minusDays(1));
    }
  }
  static BigDecimal gain(String from,String to){
    return Releases.forwardGain(from,to);
  }
  // Each event is read once. Ignore undos, imports and unknown chapter positions.
  List<Comparison> read(long user,List<Period> periods,LocalDate until,boolean releases){
    var totals=periods.stream().map(p->new Comparison(p,new Totals(),new Totals(),new Totals(),until.minusDays(1),comparableEnd(p.start,p.prior,until.minusDays(1)))).toList();
    ZoneId zone=ReaderTime.zone(db,user);
    long earliest=periods.stream().map(Period::prior).min(LocalDate::compareTo).orElseThrow().atStartOfDay(zone).toEpochSecond();
    String source=releases?"""
        select unix_timestamp(u.detected),e.id,e.title,u.before_total,u.after_total
        from updates_feed u join entries e on e.manga=u.manga
        where e.owner=? and e.status<>'Dropped' and u.detected>=e.added and u.detected>=from_unixtime(?) and u.detected<from_unixtime(?)
        """:"""
        select unix_timestamp(h.happened),e.id,e.title,h.previous,h.current_label,h.report_day,h.source,h.active_gain
        from history h join entries e on e.id=h.entry_id
        where e.owner=? and h.source in ('manual','first','reread') and (h.active_gain is null or h.active_gain>0) and not h.undone
        and h.happened>=from_unixtime(?) and h.happened<from_unixtime(?)
        """;
    db.query(source,rs->{
      LocalDate day=!releases && rs.getDate(6)!=null?rs.getDate(6).toLocalDate():Instant.ofEpochSecond(rs.getLong(1)).atZone(zone).toLocalDate();
      if(!day.isBefore(until)) return;
      var delta=!releases && rs.getBigDecimal(8)!=null?rs.getBigDecimal(8):Releases.recordedGain(releases?null:rs.getString(7),rs.getString(4),rs.getString(5));
      for(var c:totals)if(!day.isBefore(c.period.prior)){
        if(day.isBefore(c.period.start)){
          c.full.add(day,rs.getLong(2),rs.getString(3),delta);
          if(!day.isAfter(c.priorThrough))c.before.add(day,rs.getLong(2),rs.getString(3),delta);
        }else c.now.add(day,rs.getLong(2),rs.getString(3),delta);
      }
    },user,earliest-(releases?0:172800),until.atStartOfDay(zone).toEpochSecond()+(releases?0:172800));
    return totals;
  }
  /** Use the same reader-local boundaries and undo rules as the Analytics screen. */
  public String comparison(long reader,String period,boolean releases){
    var today=LocalDate.now(ReaderTime.zone(db,reader));
    var chosen=periods(today).stream().filter(p->p.name.equalsIgnoreCase(period)).findFirst().orElseThrow();
    var c=read(reader,List.of(chosen),today.plusDays(1),releases).getFirst();
    String unit=releases?"reported chapter increases":"chapters gained";
    String detail=releases?"":" · "+c.now.days.size()+" active days";
    return "This "+period+" so far · "+number(c.now.gain)+" "+unit+detail+" · "+c.now.titles.size()+" titles. "
        +chosen.start+" – "+today+". Previous "+period+" · "+chosen.prior+" – "+c.priorThrough+" · "+
        number(c.before.gain)+" "+unit+". Last "+period+" in full · "+number(c.full.gain)+" "+unit+".";
  }
  @GetMapping("/api/calendar")
  List<Board> calendar(@RequestParam(defaultValue="false")boolean releases){
    var today=LocalDate.now(ReaderTime.zone(db,owner.id()));
    return read(owner.id(),periods(today),today.plusDays(1),releases).stream().map(c->
        new Board(c.period.name,c.period.start,c.period.prior,c.now.gain,c.before.gain,
            today,c.priorThrough,c.period.start.minusDays(1),c.full.gain)).toList();
  }
  static String number(BigDecimal n){return n.stripTrailingZeros().toPlainString();}
  static String recap(Comparison c,boolean detailed){
    var t=c.now;
    boolean year=c.period.name.equals("Year");
    var diff=t.gain.subtract(year?c.full.gain:c.before.gain);
    String header=year?"Your reading year · "+c.period.start.getYear():"This week · from "+c.period.start;
    String body=header+"\n"+number(t.gain)+" chapters gained · "+t.days.size()+" active days · "+t.titles.size()+" titles\n"
        +(diff.signum()==0?"Same gain as":number(diff.abs())+(diff.signum()>0?" more than":" fewer than"))
        +" the previous "+c.period.name.toLowerCase(Locale.ROOT)+" · "+c.period.prior+" – "+
        (year?c.period.start.minusDays(1):c.priorThrough)+".";
    if(detailed){
      body+="\n\nYour reading calendar\n";
      for(var month:Month.values())body+=month.getDisplayName(java.time.format.TextStyle.SHORT,Locale.ENGLISH)
          +" · "+number(t.months.getOrDefault(month,BigDecimal.ZERO))+" chapters\n";
      body+="\n"+t.edits+" recorded progress changes. Only forward moves between known chapter numbers count.\n";
    }
    if(t.gain.signum()>0){
      body+="\nMost progress\n";
      for(var pair:t.amounts.entrySet().stream().filter(e->e.getValue().signum()>0)
          .sorted(Map.Entry.<Long,BigDecimal>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
          .limit(detailed?10:3).toList()){
        String name=LilyNews.safeText(t.names.get(pair.getKey()));
        body+="• "+name.substring(0,Math.min(90,name.length()))+" · +"+number(pair.getValue())+"\n";
      }
    }
    return body+"\n"+(year?"I’ve kept your place for the next chapter. — Lily":"Happy reading. — Lily");
  }
  String weekly(long user){
    var day=LocalDate.now(ReaderTime.zone(db,user));
    return recap(read(user,List.of(periods(day).getFirst()),day.plusDays(1),false).getFirst(),false);
  }
  String annual(long user,int year,boolean detailed){
    LocalDate start=LocalDate.of(year,1,1);
    return recap(read(user,List.of(new Period("Year",start,start.minusYears(1))),start.plusYears(1),false).getFirst(),detailed);
  }
}
