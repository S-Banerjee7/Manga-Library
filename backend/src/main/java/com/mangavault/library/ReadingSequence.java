package com.mangavault.library;

import com.mangavault.metadata.Releases;
import com.mangavault.metadata.ReadingEvidence;
import com.mangavault.metadata.ReadingEvidence.Unit;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** All writes run under the parent entry lock, in the caller's transaction. */
public final class ReadingSequence {
  private static final tools.jackson.databind.ObjectMapper JSON=new tools.jackson.databind.ObjectMapper();
  public static void describe(JdbcTemplate db,ReadingEvidence evidence,Map<String,Object> entry,Map<String,Object> result,List<String> candidates){
    if(!(entry.get("id") instanceof Number id))return;
    String cursor=Objects.toString(entry.get("chapter"),"");
    result.put("coverage","unknown");
    try{
      ReadingSequence seq=new ReadingSequence(db,id.longValue(),null,evidence);
      if(seq.verified && seq.ranked(cursor))result.put("coverage","verified");
      result.put("readLabels",candidates.stream().filter(label->seq.includes(cursor,label)).toList());
    }catch(IllegalArgumentException changed){
      result.put("readLabels",List.of());
    }
  }
  private final JdbcTemplate db;
  private final long id;
  private final String start;
  private final String session;
  private final List<String> labels;
  private final List<Map<String,Object>> records;
  private final Map<String,Integer> ordinal=new HashMap<>();
  private final boolean verified;
  private final List<Unit> units;
  private final String editionKey;
  private final ReadingEvidence sources;
  private final long owner;
  private static final BigDecimal ZERO=BigDecimal.ZERO;

  static String edition(JdbcTemplate db,long id){
    return db.queryForObject("""
        select concat(coalesce(c.edition_uid,concat('catalogue-',e.manga),'local'),'/',coalesce(e.edition,''))
        from entries e left join catalogue c on c.id=e.manga where e.id=?
        """,String.class,id);
  }

  ReadingSequence(JdbcTemplate db,long id,String session,ReadingEvidence evidence){
    this.db=db;
    this.id=id;
    this.session=session;
    editionKey=edition(db,id);
    var meta=db.queryForMap("select owner,reading_start,start_edition from entries where id=?",id);
    if(session==null){
      start=Objects.toString(meta.get("reading_start"),"");
      if(!start.isBlank() && !edition(db,id).equals(meta.get("start_edition")))
        throw new IllegalArgumentException("Check the reading start for this edition.");
    }else start=db.queryForObject("select start_label from rereads where entry_id=? and uid=?",String.class,id,session);
    records=db.queryForList("select id,label,is_read from chapters where entry_id=? order by sort_no,id",id);
    owner=((Number)meta.get("owner")).longValue();
    sources=evidence;
    units=evidence.sequence(id,owner);
    verified=!units.isEmpty();
    var source=new LinkedHashSet<String>();
    units.forEach(unit->source.add(unit.label()));
    if(source.isEmpty())for(var row:records)source.add((String)row.get("label"));
    labels=List.copyOf(source);
    for(int i=0;i<labels.size();i++)ordinal.put(labels.get(i),i);
  }

  private int rank(String label){
    return ordinal.getOrDefault(label,-1);
  }

  private int compare(String a,String b){
    if(a.equals(b))return 0;
    int left=rank(a),right=rank(b);
    if(left>=0 && right>=0)return Integer.compare(left,right);
    if(Releases.order(a).signum()>=0 && Releases.order(b).signum()>=0)return Releases.compare(a,b);
    throw new IllegalArgumentException("Check the chapter order before updating this pass.");
  }

  private boolean eligible(String label){
    return start.isBlank() || (session!=null&&start.equals("0")&&rank(start)<0) || compare(label,start)>=0;
  }
  boolean includes(String cursor,String label){
    if(cursor.isBlank())return false;
    try{return eligible(label)&&compare(label,cursor)<=0;}
    catch(IllegalArgumentException unknown){return false;}
  }
  String predecessor(String label){
    int at=rank(label);
    if(at<0)throw new IllegalArgumentException("Choose a chapter in this edition.");
    return at>0 && eligible(labels.get(at-1))?labels.get(at-1):"";
  }
  private BigDecimal numeric(String label){
    if(label.isBlank())return ZERO;
    BigDecimal n=Releases.order(label);
    if(n.signum()<0)return null;
    if(start.isBlank()||start.equals("0"))return n;
    BigDecimal begin=Releases.order(start);
    return begin.signum()<0?null:n.subtract(begin).add(BigDecimal.ONE).max(ZERO);
  }
  private boolean ranked(String label){
    return label.isBlank()||ordinal.containsKey(label);
  }
  private int offset(String label){
    return label.isBlank()?0:rank(label)+1;
  }
  void reconcile(String cursor){
    if(session!=null)return;
    var changes=new ArrayList<Object[]>();
    for(var row:records){
      String label=(String)row.get("label");
      boolean read;
      try{read=!cursor.isBlank()&&eligible(label)&&compare(label,cursor)<=0;}
      catch(IllegalArgumentException unknown){
        throw new IllegalArgumentException("Check the chapter order for this edition before changing progress.");
      }
      if(read!=(Boolean.TRUE.equals(row.get("is_read"))||"1".equals(String.valueOf(row.get("is_read")))))
        changes.add(new Object[]{read,id,row.get("id")});
    }
    if(!changes.isEmpty())db.batchUpdate("update chapters set is_read=? where entry_id=? and id=?",changes);
  }

  public record Delta(String event,BigDecimal before,BigDecimal after) {}
  public record Receipt(String edition,String boundary,List<Unit> interval,List<Delta> changes,
                        List<String> checked,Integer retained,boolean priorEligible,String selectedReport,Boolean countOnly,
                        Map<String,List<Unit>> matchedReports) {}
  public record Report(String id,String day,String end,int maximum,BigDecimal original) {}
  public record Effect(String day,String end,BigDecimal original,BigDecimal before,BigDecimal after) {}
  public static final class Ambiguous extends IllegalArgumentException {
    private final List<Report> reports;
    private final List<Effect> fixed;
    private final BigDecimal total;
    private final BigDecimal lifetime;
    private final Map<String,BigDecimal> daily;
    Ambiguous(List<Report> reports,List<Effect> fixed,BigDecimal total,Reading.Totals totals){
      super(reports.size()==1?"How many chapters remain from this report? Enter 0 to "+reports.getFirst().maximum()+"."
          :"Choose the report containing the corrected chapter.");
      this.reports=List.copyOf(reports);
      this.fixed=List.copyOf(fixed);
      this.total=total;
      this.lifetime=totals.gains().get("total");
      var impacted=new TreeMap<String,BigDecimal>();
      var dates=new HashSet<String>();
      for(var r:reports)dates.add(r.day());
      for(var r:fixed)dates.add(r.day());
      for(var day:dates)if(!day.isBlank())impacted.put(day,totals.daily().getOrDefault(java.time.LocalDate.parse(day),ZERO));
      this.daily=Map.copyOf(impacted);
    }
    public List<Report> reports(){return reports;}
    public List<Effect> fixed(){return fixed;}
    public BigDecimal total(){return total;}
    public BigDecimal lifetime(){return lifetime;}
    public Map<String,BigDecimal> daily(){return daily;}
  }

  private static BigDecimal original(Map<String,Object> row){
    var saved=receipt(row.get("credit_labels"));
    if(saved!=null&&!saved.interval().isEmpty())return BigDecimal.valueOf(saved.interval().size());
    BigDecimal from=(BigDecimal)row.get("credit_from"),to=(BigDecimal)row.get("credit_to");
    return from==null||to==null?to:to.subtract(from);
  }

  static void describeCredit(Map<String,Object> row){
    try{
      if("reported".equals(row.get("activity_basis")))row.put("original_gain",original(row));
      if("correction".equals(row.get("activity_basis"))){
        var r=receipt(row.get("credit_labels"));
        if(r!=null&&Boolean.TRUE.equals(r.countOnly())&&r.changes().size()==1){
          row.put("count_before",r.changes().getFirst().before());
          row.put("count_after",r.changes().getFirst().after());
        }
      }
    }catch(RuntimeException legacy){
      // Older or incomplete evidence is not a reason to invent an amount.
    }finally{row.remove("credit_labels");}
  }

  private Ambiguous question(List<Report> possible,List<Delta> changes,List<Map<String,Object>> rows){
    Map<String,Delta> byId=new HashMap<>();
    for(var d:changes)byId.put(d.event(),d);
    var fixed=new ArrayList<Effect>();
    BigDecimal total=ZERO;
    for(var row:rows){
      total=total.add((BigDecimal)row.get("active_gain"));
      Delta d=byId.get(row.get("event_uid"));
      if(d!=null)fixed.add(new Effect(Objects.toString(row.get("report_day"),""),
          (String)row.get("current_label"),original(row),d.before(),d.after()));
    }
    return new Ambiguous(possible,fixed,total,Reading.totals(db,owner));
  }

  private static Receipt receipt(Object raw){
    if(raw==null || !raw.toString().stripLeading().startsWith("{"))return null;
    return JSON.readValue(raw.toString(),Receipt.class);
  }

  public record EvidenceCheck(String state,int recorded,int missing,int renamed,boolean reordered,
                              boolean spacingChanged,boolean sourcesChanged,String example) {}

  static EvidenceCheck unavailable(String state,int recorded){
    return new EvidenceCheck(state,recorded,0,0,false,false,false,"");
  }

  static EvidenceCheck compareEvidence(Object raw,String edition,List<Unit> available){
    Receipt snapshot;
    try{snapshot=receipt(raw);}catch(RuntimeException incomplete){return unavailable("unavailable",0);}
    if(snapshot==null||snapshot.interval()==null||snapshot.interval().isEmpty())return unavailable("unavailable",0);
    var saved=snapshot.interval();
    if(!edition.equals(snapshot.edition()))return unavailable("edition",saved.size());
    if(available.isEmpty())return unavailable("unavailable",saved.size());
    var order=new HashMap<String,Integer>();
    for(int i=0;i<available.size();i++){
      if(order.put(available.get(i).identity(),i)!=null)return unavailable("unavailable",saved.size());
    }
    int missing=0,renamed=0,prior=-1;
    boolean reordered=false,spacing=false,sources=false;
    String example="";
    for(Unit old:saved){
      if(old==null||old.identity()==null||old.identity().isBlank()||old.sources()==null)
        return unavailable("unavailable",saved.size());
      Integer at=order.get(old.identity());
      if(at==null){
        missing++;
        if(example.isEmpty())example=old.label()+" · missing";
        continue;
      }
      var current=available.get(at);
      if(!Objects.equals(current.label(),old.label())){
        renamed++;
        if(example.isEmpty())example=old.label()+" → "+current.label();
      }
      if(prior>=0){
        reordered|=at<=prior;
        spacing|=at>prior+1;
      }
      sources|=!new HashSet<>(current.sources()).equals(new HashSet<>(old.sources()));
      prior=at;
    }
    boolean changed=missing>0||renamed>0||reordered||spacing||sources;
    return new EvidenceCheck(changed?"changed":"match",saved.size(),missing,renamed,reordered,spacing,sources,example);
  }

  private List<Unit> interval(int left,int right){
    if(verified)return List.copyOf(units.subList(left,right));
    return labels.subList(left,right).stream().map(label->new Unit(label,"",List.of())).toList();
  }

  private List<String> checked(){
    return records.stream().filter(r->Boolean.TRUE.equals(r.get("is_read"))||"1".equals(String.valueOf(r.get("is_read"))))
        .map(r->(String)r.get("label")).toList();
  }

  // A retained prefix is measured against the original interval, never against
  // the distance between two mutable chapter numbers.
  private BigDecimal retained(Map<String,Object> row,String after){
    if(after.isBlank())return ZERO;
    var raw=row.get("credit_labels");
    var snapshot=receipt(raw);
    if(snapshot!=null && !editionKey.equals(snapshot.edition()))
      throw new IllegalArgumentException("Check the original reading edition before correcting this report.");
    List<Unit> frozen=snapshot!=null?snapshot.interval():raw==null?List.of():
        Arrays.stream(JSON.readValue(raw.toString(),String[].class)).map(l->new Unit(l,"",List.of())).toList();
    BigDecimal active=(BigDecimal)row.get("active_gain");
    if(!frozen.isEmpty()){
      String identity=verified&&rank(after)>=0?units.get(rank(after)).identity():"";
      for(int i=0;i<frozen.size();i++){
        Unit u=frozen.get(i);
        if(!identity.isEmpty()&&!u.identity().isEmpty()?identity.equals(u.identity()):after.equals(u.label()))
          return BigDecimal.valueOf(i+1).min(active);
      }
      if(after.equals(row.get("previous")))return ZERO;
      if(verified&&!frozen.getFirst().identity().isEmpty()&&!identity.isEmpty()){
        var indexes=new HashMap<String,Integer>();
        for(int i=0;i<units.size();i++)indexes.put(units.get(i).identity(),i);
        int count=0,previous=-1;
        for(Unit u:frozen){
          int position=indexes.getOrDefault(u.identity(),-1);
          if(position<=previous)return null;
          previous=position;
          if(position<=rank(after))count++;
        }
        return BigDecimal.valueOf(count).min(active);
      }
      try{
        if(compare(after,frozen.getFirst().label())<0)return ZERO;
        if(compare(after,frozen.getLast().label())>=0)return active;
      }catch(IllegalArgumentException unknown){return null;}
      return null;
    }
    String end=(String)row.get("current_label");
    if(after.equals(end))return active;
    if(after.equals(row.get("previous")))return ZERO;
    BigDecimal from=(BigDecimal)row.get("credit_from"),to=(BigDecimal)row.get("credit_to");
    if(verified&&rank(end)>=0&&rank(after)>=0){
      int removed=rank(end)-rank(after);
      if(removed<=0)return active;
      BigDecimal original=from==null?to:to.subtract(from);
      if(original.stripTrailingZeros().scale()<=0 && original.compareTo(BigDecimal.valueOf(rank(end)+1))<=0)
        return original.subtract(BigDecimal.valueOf(removed)).max(ZERO).min(active);
    }
    BigDecimal cap=numeric(after);
    return from==null||cap==null?null:cap.subtract(from).max(ZERO).min(active);
  }

  // Duplicate protection is pass-local and covers only the active prefix. Undo
  // removes a whole award. A correction can release just its suffix for reading again.
  private List<Map<String,Object>> awards(){
    return db.queryForList("""
        select event_uid,report_day,previous,current_label,credit_from,credit_to,active_gain,credit_labels,activity_basis
        from history where entry_id=? and session_uid <=> ? and not undone and active_gain>0
        and activity_basis in ('reported','verified') order by id desc
        """,id,session);
  }

  // Freeze later corroboration on the new operation only. An old report stays
  // reported, including its original amount, day and lack of evidence at entry.
  private final Map<String,List<Unit>> matched=new HashMap<>();
  private final Map<String,List<Unit>> discovered=new HashMap<>();
  private boolean loaded;
  private List<Unit> corroborated(Map<String,Object> row,Receipt saved){
    if(!verified||saved==null||!editionKey.equals(saved.edition())||!start.equals(saved.boundary()))return List.of();
    if(!loaded){
      loaded=true;
      var evidence=db.queryForList("""
          select credit_labels from history where entry_id=? and session_uid <=> ? and not undone
            and json_type(json_extract(credit_labels,'$.matchedReports'))='OBJECT' order by id
          """,String.class,id,session);
      for(var raw:evidence){
        var snapshot=receipt(raw);
        if(snapshot!=null&&editionKey.equals(snapshot.edition())&&start.equals(snapshot.boundary())
            &&snapshot.matchedReports()!=null)snapshot.matchedReports().forEach(matched::putIfAbsent);
      }
    }
    String event=(String)row.get("event_uid");
    if(event==null)return List.of();
    if(matched.containsKey(event))return matched.get(event);
    if(discovered.containsKey(event))return discovered.get(event);
    String before=Objects.toString(row.get("previous"),"");
    String end=Objects.toString(row.get("current_label"),"");
    if(!ranked(before)||rank(end)<0||!ranked(start))return List.of();
    int first=Math.max(0,rank(start));
    int left=Math.max(first,offset(before)),right=offset(end);
    BigDecimal count=original(row);
    if(count==null||right<=left||count.compareTo(BigDecimal.valueOf(right-left))!=0
        ||count.compareTo((BigDecimal)row.get("active_gain"))!=0)return List.of();
    var span=interval(left,right);
    // A previous local chapter list must also agree exactly, including specials.
    if(!saved.interval().isEmpty()&&!saved.interval().stream().map(Unit::label).toList()
        .equals(span.stream().map(Unit::label).toList()))return List.of();
    discovered.put(event,span);
    return span;
  }

  private record Prefix(Set<String> credited, List<Delta> cut) {}

  // A later feed can move an already-credited chapter across the cursor. Its
  // original award determines the cut. A fresh position alone must not earn it twice.
  private Prefix prefix(String target){
    if(!verified || rank(target)<0)return new Prefix(Set.of(),null);
    String key=units.get(rank(target)).identity();
    Set<String> credited=new HashSet<>();
    List<Delta> later=new ArrayList<>();
    for(var row:awards()){
      BigDecimal amount=(BigDecimal)row.get("active_gain");
      String uid=(String)row.get("event_uid");
      Receipt receipt=receipt(row.get("credit_labels"));
      if(receipt!=null&&!editionKey.equals(receipt.edition()))break;
      if(receipt!=null){
        var known="verified".equals(row.get("activity_basis"))?receipt.interval():corroborated(row,receipt);
        if(!known.isEmpty()&&amount.stripTrailingZeros().scale()<=0){
          int limit=Math.min(amount.intValueExact(),known.size());
          for(int i=0;i<limit;i++){
            String identity=known.get(i).identity();
            credited.add(identity);
            if(identity.equals(key)){
              BigDecimal keep=BigDecimal.valueOf(i+1);
              if(keep.compareTo(amount)<0)later.add(new Delta(uid,amount,keep));
              return new Prefix(credited,List.copyOf(later));
            }
          }
        }
      }
      later.add(new Delta(uid,amount,ZERO));
    }
    return new Prefix(credited,null);
  }

  List<Delta> corrections(String after,Integer remaining,String reportId){
    var frozen=prefix(after).cut();
    if(frozen!=null){
      if(remaining!=null||reportId!=null)throw new IllegalArgumentException("Use the recorded chapter order without a count.");
      return frozen;
    }
    var deltas=new ArrayList<Delta>();
    var possible=new ArrayList<Report>();
    var rows=awards();
    for(var row:rows){
      BigDecimal prior=(BigDecimal)row.get("active_gain");
      String event=(String)row.get("event_uid");
      BigDecimal keep=retained(row,after);
      if(keep==null){
        if(sources.loading(id,owner))throw new IllegalArgumentException("Still checking linked chapters. Retry this correction shortly.");
        if(!"reported".equals(row.get("activity_basis"))||prior.stripTrailingZeros().scale()>0){
          if(!possible.isEmpty())break;
          throw new IllegalArgumentException("Check the original chapter mapping before correcting this pass.");
        }
        possible.add(new Report(event,Objects.toString(row.get("report_day"),""),
            (String)row.get("current_label"),prior.intValueExact(),original(row)));
        continue;
      }
      // An exact older endpoint resolves newer unknown reports automatically.
      if(!possible.isEmpty()){
        if(!after.equals(row.get("current_label"))&&prior.compareTo(keep)==0)break;
        for(var option:possible)deltas.add(new Delta(option.id(),BigDecimal.valueOf(option.maximum()),ZERO));
        possible.clear();
      }
      if(keep.compareTo(prior)!=0)deltas.add(new Delta(event,prior,keep));
      // The saved incoming cursor can itself be an earlier correction.
      // Reaching it reverses this report without reopening older aggregates.
      if(keep.signum()>0||after.equals(row.get("previous")))break;
    }
    if(possible.isEmpty()){
      if(remaining!=null||reportId!=null)throw new IllegalArgumentException("The chapter order is known. Retry without a count.");
      return deltas;
    }
    if(remaining==null||remaining<0||reportId==null&&possible.size()>1)
      throw question(possible,deltas,rows);
    int fixedSize=deltas.size();
    for(var option:possible){
      boolean selected=reportId==null||option.id().equals(reportId);
      int keep=selected?remaining:0;
      if(keep>option.maximum())throw question(possible,deltas.subList(0,fixedSize),rows);
      if(keep<option.maximum())deltas.add(new Delta(option.id(),BigDecimal.valueOf(option.maximum()),BigDecimal.valueOf(keep)));
      if(selected)return deltas;
    }
    throw new IllegalArgumentException("That report is no longer available in this pass.");
  }

  private void adjust(List<Delta> deltas,boolean restore){
    for(Delta d:deltas){
      if(db.update("""
          update history set active_gain=? where entry_id=? and session_uid <=> ? and event_uid=?
          and not undone and active_gain=?
          """,restore?d.before():d.after(),id,session,d.event(),restore?d.after():d.before())!=1)
        throw new IllegalStateException("Reading activity changed. Reload this title.");
    }
  }

  private void restore(String event,String cursor){
    var original=db.queryForMap("""
        select h.credit_labels from history h join history u on u.entry_id=h.entry_id and u.reverses=h.event_uid
        where h.entry_id=? and h.session_uid <=> ? and u.event_uid=? and h.undone
        """,id,session,event);
    var saved=receipt(original.get("credit_labels"));
    if(saved==null){reconcile(cursor);legacyReplay();return;}
    if(!editionKey.equals(saved.edition())||!start.equals(saved.boundary()))
      throw new IllegalArgumentException("Reading edition or starting chapter has changed.");
    adjust(saved.changes(),true);
    if(Boolean.TRUE.equals(saved.countOnly())&&session==null)return;
    if(session==null){
      var read=new HashSet<>(saved.checked());
      var updates=new ArrayList<Object[]>();
      for(var row:records)updates.add(new Object[]{read.contains(row.get("label")),id,row.get("id")});
      if(!updates.isEmpty())db.batchUpdate("update chapters set is_read=? where entry_id=? and id=?",updates);
    }else db.update("update rereads set eligible=? where entry_id=? and uid=?",saved.priorEligible(),id,session);
  }

  // A count-only edit can remove an older award while leaving later ones
  // active. Only rewind the clock across a completely reversed suffix.
  private void restoreActivityTime(List<Delta> deltas){
    if(session!=null||deltas.stream().noneMatch(d->d.after().signum()==0))return;
    var suffix=db.queryForList("""
        select prior_read from history where entry_id=? and session_uid is null and not undone
          and activity_basis in ('reported','verified') and active_gain=0
          and id>(select coalesce(max(id),0) from history where entry_id=? and session_uid is null
            and not undone and activity_basis in ('reported','verified') and active_gain>0)
        order by id limit 1
        """,id,id);
    if(!suffix.isEmpty())db.update("update entries set last_read=? where id=?",suffix.getFirst().get("prior_read"),id);
  }

  Ambiguous countOptions(){
    var rows=awards();
    var options=new ArrayList<Report>();
    for(var row:rows){
      if(!"reported".equals(row.get("activity_basis"))||row.get("report_day")==null)continue;
      var saved=receipt(row.get("credit_labels"));
      BigDecimal value=(BigDecimal)row.get("active_gain");
      if(saved==null||!editionKey.equals(saved.edition())||!start.equals(saved.boundary())
          ||value.stripTrailingZeros().scale()>0||value.compareTo(BigDecimal.valueOf(999999999))>0)continue;
      options.add(new Report((String)row.get("event_uid"),row.get("report_day").toString(),
          (String)row.get("current_label"),value.intValueExact(),original(row)));
    }
    return options.isEmpty()?null:question(options,List.of(),rows);
  }

  Ambiguous requireReports(){
    var result=countOptions();
    if(result==null)throw new IllegalArgumentException("No adjustable reader reports in this pass.");
    return result;
  }

  void reduce(String event,String reportId,Integer remaining,boolean eligible){
    var choices=requireReports();
    if(reportId==null&&remaining==null)throw choices;
    Report report=choices.reports().stream().filter(r->r.id().equals(reportId)).findFirst()
        .orElseThrow(()->new IllegalArgumentException("Choose a reader report from this pass."));
    if(remaining==null||remaining<0||remaining>=report.maximum())throw new IllegalArgumentException("Enter a lower count, including zero.");
    var delta=List.of(new Delta(reportId,BigDecimal.valueOf(report.maximum()),BigDecimal.valueOf(remaining)));
    var saved=new Receipt(editionKey,start,List.of(),delta,List.of(),remaining,eligible,reportId,true,null);
    adjust(delta,false);
    restoreActivityTime(delta);
    db.update("""
        update history set active_gain=0,activity_basis='correction',credit_labels=?
        where entry_id=? and event_uid=?
        """,JSON.writeValueAsString(saved),id,event);
  }

  void record(String event,String before,String after,boolean earned,boolean undo,Integer amount,boolean priorEligible,String reportId){
    if(reportId!=null&&(earned||undo||amount==null))throw new IllegalArgumentException("Choose a report only when correcting reading.");
    if(undo){restore(event,after);return;}
    if(!after.isBlank()&&!eligible(after))
      throw new IllegalArgumentException("Choose a chapter at or after the start of this pass.");
    boolean ordered=!labels.isEmpty()&&ranked(before)&&ranked(after)&&(ranked(start)||session!=null&&start.equals("0"));
    int first=Math.max(0,rank(start));
    int left=Math.max(first,offset(before)),right=Math.max(first,offset(after));
    BigDecimal from=ordered?BigDecimal.valueOf(left-first):numeric(before);
    BigDecimal to=ordered?BigDecimal.valueOf(right-first):numeric(after);
    boolean comparable=from!=null&&to!=null;
    BigDecimal gain=earned&&comparable?to.subtract(from).max(ZERO):ZERO;
    if(earned&&amount!=null){
      BigDecimal count=BigDecimal.valueOf(amount);
      if(amount<=0||after.isBlank()||before.equals(after)||comparable&&gain.compareTo(count)<0)
        throw new IllegalArgumentException("Enter a positive count within the new reading range.");
      if(ordered && gain.compareTo(count)!=0)
        throw new IllegalArgumentException("Use the chapter list or set a starting chapter first.");
      if(!comparable){
        if(Boolean.TRUE.equals(db.queryForObject("""
            select exists(select 1 from history where entry_id=? and session_uid <=> ?
            and current_label=? and active_gain>0 and not undone)
            """,Boolean.class,id,session,after)))
          throw new IllegalArgumentException("This reading endpoint is already recorded.");
        from=null;
        to=count;
      }else from=to.subtract(count);
      gain=count;
    }
    boolean backwards=after.isBlank()|| (comparable?to.compareTo(from)<0:!earned);
    Prefix prior=prefix(after);
    List<Delta> deltas;
    List<Unit> evidence=List.of();
    if(prior.cut()!=null){
      if(amount!=null)throw new IllegalArgumentException("This chapter already belongs to the recorded sequence.");
      gain=ZERO;
      deltas=prior.cut();
    }else{
      deltas=backwards?corrections(after,amount,reportId):List.of();
      if(!earned&&!backwards&&amount!=null)throw new IllegalArgumentException("This correction needs no count.");
      if(ordered&&right>left&&earned){
        evidence=interval(left,right).stream().filter(u->!prior.credited().contains(u.identity())).toList();
        gain=BigDecimal.valueOf(evidence.size());
        if(amount!=null&&gain.compareTo(BigDecimal.valueOf(amount))!=0)
          throw new IllegalArgumentException("Count only chapters not already recorded in this pass.");
      }
    }
    if(verified&&!deltas.isEmpty())evidence=units;
    var snapshot=new Receipt(editionKey,start,evidence,deltas,checked(),!earned?amount:null,priorEligible,reportId,false,
        discovered.isEmpty()?null:Map.copyOf(discovered));
    reconcile(after);
    adjust(deltas,false);
    restoreActivityTime(deltas);
    db.update("""
        update history set credit_from=?,credit_to=?,active_gain=?,activity_basis=?,credit_labels=?
        where entry_id=? and event_uid=?
        """,from,to,gain,gain.signum()>0?(ordered&&verified?"verified":"reported"):"correction",
        JSON.writeValueAsString(snapshot),id,event);
  }

  // Compatibility only for pre-receipt V33 actions, after newer actions have been undone.
  private void legacyReplay(){
    var rows=db.queryForList("""
        select id,previous,current_label,credit_from,credit_to,active_gain,credit_labels,activity_basis from history
        where entry_id=? and session_uid <=> ? and not undone and activity_basis in ('reported','verified','correction') order by id desc
        """,id,session);
    var changes=new ArrayList<Object[]>();
    String ceiling=null;
    for(var row:rows){
      BigDecimal from=(BigDecimal)row.get("credit_from"),to=(BigDecimal)row.get("credit_to");
      String end=(String)row.get("current_label");
      if("correction".equals(row.get("activity_basis"))){
        if(end.isBlank()||from!=null&&to!=null&&to.compareTo(from)<0){
          if(ceiling==null||end.isBlank()||!ceiling.isBlank()&&compare(end,ceiling)<0)ceiling=end;
        }
        continue;
      }
      BigDecimal gain=to.subtract(from);
      if(ceiling!=null){
        if(ceiling.isBlank())gain=ZERO;
        else if(row.get("credit_labels")!=null){
          try{
            String[] frozen=JSON.readValue(row.get("credit_labels").toString(),String[].class);
            int count=0;
            for(String label:frozen){
              if(compare(label,ceiling)>0)break;
              count++;
            }
            gain=BigDecimal.valueOf(count);
          }catch(Exception ex){throw new IllegalArgumentException("Check the chapter order before correcting this pass.",ex);}
        }else{
          BigDecimal cap=numeric(ceiling);
          if(cap==null)throw new IllegalArgumentException("Check the chapter order before correcting this pass.");
          gain=to.min(cap).subtract(from).max(ZERO);
        }
      }
      if(gain.compareTo((BigDecimal)row.get("active_gain"))!=0)changes.add(new Object[]{gain,id,row.get("id")});
    }
    if(!changes.isEmpty())db.batchUpdate("update history set active_gain=? where entry_id=? and id=?",changes);
  }
}
