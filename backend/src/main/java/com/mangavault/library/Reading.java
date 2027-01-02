package com.mangavault.library;

import com.mangavault.auth.ReaderTime;
import com.mangavault.importer.Parser;
import com.mangavault.metadata.Releases;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class Reading {
  final JdbcTemplate db;
  final Library library;
  @org.springframework.beans.factory.annotation.Autowired
  private com.mangavault.metadata.ReadingEvidence evidence;

  // Every activity projection uses the same history alias. Pre-V33 rows keep
  // their previous eligibility until their original meaning can be established.
  public static final String ACTIVE="not h.undone and h.source in ('manual','first','reread') "+
      "and (h.active_gain is null or h.active_gain>0)";

  public record Command(long revision,String action,String uid,String label,String target,
                        boolean full,boolean confirm,String requestId,String reportId) {
    public Command(long revision,String action,String uid,String label,String target,boolean full,boolean confirm,String requestId){
      this(revision,action,uid,label,target,full,confirm,requestId,null);
    }
  }

  static java.time.LocalDate reportDay(long epochSecond,java.time.ZoneId zone){
    return Instant.ofEpochSecond(epochSecond).atZone(zone).toLocalDate();
  }

  // Called immediately after a single history insert on the same transactional connection.
  static void stamp(JdbcTemplate db,Object entry,String event,String session,String reversal) {
    var h=db.queryForMap("""
        select h.id,e.owner,unix_timestamp(h.happened) stamp from history h
        join entries e on e.id=h.entry_id where h.id=last_insert_id() and e.id=?
        """,entry);
    var zone=ReaderTime.zone(db,((Number)h.get("owner")).longValue());
    var day=reportDay(((Number)h.get("stamp")).longValue(),zone);
    db.update("update history set report_day=?,report_zone=?,event_uid=?,session_uid=?,reverses=? where id=?",
        day,zone.getId(),event==null?UUID.randomUUID().toString():event,session,reversal,h.get("id"));
  }

  private static void require(boolean ok,String message) {
    if(!ok) throw new IllegalArgumentException(message);
  }

  private static String position(String value) {
    String label=Parser.clean(value);
    Parser.validate("Position",label);
    require(!label.isBlank(),"Enter a chapter or starting label.");
    return label;
  }

  public List<Map<String,Object>> passes(long reader,long id) {
    return db.queryForList("""
        select r.* from rereads r join entries e on r.entry_id=e.id
        where e.owner=? and e.id=? order by r.open_slot desc,r.started desc limit 100
        """,reader,id);
  }

  record Totals(Map<String,BigDecimal> gains,Map<LocalDate,BigDecimal> daily) {}

  static Totals totals(JdbcTemplate db,long reader) {
    var gains=new TreeMap<String,BigDecimal>();
    var daily=new TreeMap<LocalDate,BigDecimal>();
    for(String key:List.of("ordinary","reread","legacy")) gains.put(key,BigDecimal.ZERO);
    db.query("""
        select h.previous,h.current_label,h.source,h.report_day,h.active_gain,h.activity_basis from history h
        join entries e on e.id=h.entry_id where e.owner=? and %s
        """.formatted(ACTIVE),rs->{
      String bucket=rs.getDate(4)==null?"legacy":"reread".equals(rs.getString(3))?"reread":"ordinary";
      BigDecimal amount=rs.getBigDecimal(5)!=null?rs.getBigDecimal(5):Releases.recordedGain(rs.getString(3),rs.getString(1),rs.getString(2));
      if(amount.signum()>0&&rs.getDate(4)!=null)daily.merge(rs.getDate(4).toLocalDate(),amount,BigDecimal::add);
      gains.merge(bucket,amount,BigDecimal::add);
      String basis=rs.getString(6);
      if("reported".equals(basis)||"verified".equals(basis))gains.merge(basis,amount,BigDecimal::add);
    },reader);
    gains.put("total",gains.get("ordinary").add(gains.get("reread")).add(gains.get("legacy")));
    gains.putIfAbsent("verified",BigDecimal.ZERO);
    gains.putIfAbsent("reported",BigDecimal.ZERO);
    return new Totals(gains,daily);
  }

  public Map<String,Object> lifetime(long reader) {
    var totals=totals(db,reader);
    var gains=totals.gains();
    var days=totals.daily().keySet();
    int longest=0,run=0;
    LocalDate last=null;
    for(LocalDate day:days){
      run=last!=null&&last.plusDays(1).equals(day)?run+1:1;
      longest=Math.max(longest,run);
      last=day;
    }
    return Map.of("activity",gains,"datedDays",days.size(),"longest",longest,"sessions",db.queryForList("""
        select r.phase,count(*) amount from rereads r join entries e on e.id=r.entry_id
        where e.owner=? group by r.phase
        """,reader));
  }

  public void apply(long reader,long id,Command c,String origin) {
    String reportId=c.reportId;
    if(reportId!=null&&!"retain".equals(c.action)&&!"reduce".equals(c.action))throw new IllegalArgumentException("Unexpected report selection.");
    Integer amount=null;
    if("report".equals(c.action)||"retain".equals(c.action)){
      require(c.target!=null&&c.target.matches("[0-9]{1,9}"),"Enter the chapter count.");
      amount=Integer.valueOf(c.target);
      c=new Command(c.revision,"retain".equals(c.action)?"correct":"read",c.uid,c.label,null,c.full,c.confirm,c.requestId);
    }
    if("correct".equals(c.action))evidence.prepare(reader,id);
    boolean priorEligible=false;
    var entry=library.lock(reader,id,c.revision);
    require(!"Dropped".equals(entry.get("status")),"Resume this title first.");
    String event=UUID.fromString(Objects.requireNonNullElse(c.requestId,"")).toString();
    var edition=db.queryForObject("""
        select concat(coalesce(c.edition_uid,concat('catalogue-',e.manga),'local'),'/',coalesce(e.edition,''))
        from entries e left join catalogue c on c.id=e.manga where e.id=?
        """,String.class,id);
    String before,after,session,reverse=null,source="pass-"+c.action;
    if("start".equals(c.action)){
      require(Library.started(entry),"Save reading progress before starting a reread.");
      before=position(c.label);
      after=position(c.target);
      session=event;
      require(!before.equals(after) && (Releases.order(before).signum()<0 || Releases.order(after).signum()<0 ||
          Releases.compare(after,before)>0),"Choose a later endpoint.");
      require(!c.full || (c.confirm && (Releases.order(before).signum()<0 || Releases.order(before).signum()==0
          || "1".equals(before))),"Confirm the edition beginning and endpoint or start a partial pass.");
      require(db.queryForList("select uid from rereads where entry_id=? and open_slot=1 for update",id).isEmpty(),
          "Finish or abandon the current reread first.");
      db.update("""
          insert into rereads(entry_id,uid,edition_key,start_label,current_label,original_target,target,full_pass,phase)
          values(?,?,?,?,?,?,?,?,'active')
          """,id,session,edition,before,before,after,after,c.full);
    } else {
      session=c.uid;
      var pass=db.queryForMap("select * from rereads where entry_id=? and uid=? and open_slot=1 for update",id,session);
      priorEligible=Boolean.TRUE.equals(pass.get("eligible"))||"1".equals(Objects.toString(pass.get("eligible")));
      boolean active="active".equals(pass.get("phase"));
      before=(String)pass.get("current_label");
      String target=(String)pass.get("target");
      after=before;
      require(Objects.equals(edition,pass.get("edition_key")) || Set.of("abandon","pause","partial").contains(c.action),
          "Edition changed. Check the original match or close this pass and start another.");
      require(active || Set.of("resume","abandon","partial").contains(c.action),"Resume the reread first.");
      switch(c.action) {
        case "pause","resume" -> {
          require(active=="pause".equals(c.action),"This session has already changed.");
          after=active?"paused":"active";
          db.update("update rereads set phase=? where entry_id=? and uid=?",after,id,session);
        }
        case "extend" -> {
          before=target;
          after=position(c.target);
          require(Releases.ahead(after,target),"Choose a later comparable endpoint.");
          db.update("update rereads set target=?,eligible=false where entry_id=? and uid=?",after,id,session);
        }
        case "reduce" -> {
          require(c.label==null||c.label.isBlank(),"A count correction cannot change position.");
          require(c.target==null||c.target.matches("[0-9]{1,9}"),"Enter the count still read.");
          library.reduce(reader,id,c.uid,before,c.target==null?null:Integer.valueOf(c.target),
              reportId,origin,event,priorEligible);
          return;
        }
        case "read","correct","undo" -> {
          if("undo".equals(c.action)) {
            var candidates=db.queryForList("""
                select id,event_uid,previous,current_label,source from history where entry_id=? and session_uid=?
                and source in ('reread','pass-correct') and not undone order by id desc limit 1 for update
                """,id,session);
            require(!candidates.isEmpty()
                && before.equals(candidates.getFirst().get("current_label")),"No safe reread update to undo.");
            var previous=candidates.getFirst();
            after=(String)previous.get("previous");
            reverse=(String)previous.get("event_uid");
            db.update("update history set undone=true where id=?",previous.get("id"));
          } else {
            after=position(c.label);
            if(before.equals(after) && (!"read".equals(c.action) || !before.equals(pass.get("start_label")) ||
                !db.queryForList("select id from history where entry_id=? and session_uid=? and source in ('reread','pass-correct') and not undone limit 1",
                    id,session).isEmpty()))return;
            if("read".equals(c.action)) source="reread";
            require(!Releases.ahead(after,target),"Extend the endpoint before passing it.");
          }
          db.update("update rereads set current_label=?,eligible=? where entry_id=? and uid=?",
              after,"reread".equals(source) && after.equals(target),id,session);
        }
        case "full","partial","abandon" -> {
          require(c.confirm,"Confirm closing this session.");
          if("full".equals(c.action)) require(active && target.equals(before) &&
              db.queryForObject("select full_pass and eligible from rereads where entry_id=? and uid=?",Boolean.class,id,session),
              "Only a full pass with a reading update to the confirmed endpoint can finish here.");
          after="abandon".equals(c.action)?"abandoned":c.action;
          db.update("update rereads set phase=?,open_slot=null,closed=now(6) where entry_id=? and uid=?",after,id,session);
        }
        default -> throw new IllegalArgumentException("Unknown session action.");
      }
    }
    db.update("insert into history(entry_id,previous,current_label,source,origin) values(?,?,?,?,?)",
        id,before,after,source,origin);
    stamp(db,id,event,session,reverse);
    if(Set.of("read","correct","undo").contains(c.action)){
      var passSequence=new ReadingSequence(db,id,session,evidence);
      boolean first="read".equals(c.action) && db.queryForObject(
          "select count(*) from history where entry_id=? and session_uid=? and source in ('reread','pass-correct') and not undone",
          Long.class,id,session)==1L;
      passSequence.record(event,first?"":before,after,"read".equals(c.action),"undo".equals(c.action),amount,priorEligible,reportId);
    }
    db.update("update entries set revision=revision+1,modified=now(6) where id=?",id);
  }
}
