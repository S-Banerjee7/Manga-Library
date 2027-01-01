package com.mangavault.library;

import com.mangavault.metadata.Releases;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** All writes run under the parent entry lock, in the caller's transaction. */
public final class ReadingSequence {
  private static final tools.jackson.databind.ObjectMapper JSON=new tools.jackson.databind.ObjectMapper();
  public static void describe(JdbcTemplate db,Map<String,Object> entry,Map<String,Object> result,List<String> candidates){
    if(!(entry.get("id") instanceof Number id))return;
    String cursor=Objects.toString(entry.get("chapter"),"");
    result.put("coverage","unknown");
    try{
      ReadingSequence seq=new ReadingSequence(db,id.longValue(),null);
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
  private static final BigDecimal ZERO=BigDecimal.ZERO;

  static String edition(JdbcTemplate db,long id){
    return db.queryForObject("""
        select concat(coalesce(c.edition_uid,concat('catalogue-',e.manga),'local'),'/',coalesce(e.edition,''))
        from entries e left join catalogue c on c.id=e.manga where e.id=?
        """,String.class,id);
  }

  ReadingSequence(JdbcTemplate db,long id,String session){
    this.db=db;
    this.id=id;
    this.session=session;
    var meta=db.queryForMap("""
        select e.reading_start,e.start_edition,rf.feed_key,rf.next_page,rf.problem,rf.checked
        from entries e left join catalogue c on c.id=e.manga
        left join release_feeds rf on rf.feed_key=coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id))
        where e.id=?
        """,id);
    if(session==null){
      start=Objects.toString(meta.get("reading_start"),"");
      if(!start.isBlank() && !edition(db,id).equals(meta.get("start_edition")))
        throw new IllegalArgumentException("Check the reading start for this edition.");
    }else start=db.queryForObject("select start_label from rereads where entry_id=? and uid=?",String.class,id,session);
    records=db.queryForList("select id,label,is_read from chapters where entry_id=? order by sort_no,id",id);
    String feed=Objects.toString(meta.get("feed_key"),"");
    var source=new LinkedHashSet<String>();
    boolean complete=!feed.isEmpty()&&!feed.startsWith("local:") && meta.get("checked")!=null
        && meta.get("problem")==null && meta.get("next_page")==null;
    if(complete) {
      var rows=db.queryForList("""
          select jt.lbl,jt.link_url from release_feeds f join json_table(f.releases,'$[*]'
          columns(seq for ordinality,lbl varchar(100) path '$.label',link_url varchar(1800) path '$.readerUrl')) jt on true
          where f.feed_key=? order by jt.seq desc
          """,feed);
      var urls=new HashSet<String>();
      for(var row:rows){
        String label=Objects.toString(row.get("lbl"),"");
        String url=Objects.toString(row.get("link_url"),"");
        if(label.isBlank()||!url.startsWith("https://")||!urls.add(url)||!source.add(label))complete=false;
      }
    }
    verified=complete&&!source.isEmpty();
    if(!verified)source.clear();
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
    return start.isBlank() || compare(label,start)>=0;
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
      catch(IllegalArgumentException unknown){continue;}
      if(read!=(Boolean.TRUE.equals(row.get("is_read"))||"1".equals(String.valueOf(row.get("is_read")))))
        changes.add(new Object[]{read,id,row.get("id")});
    }
    if(!changes.isEmpty())db.batchUpdate("update chapters set is_read=? where entry_id=? and id=?",changes);
  }

  // A report and a verified list are different kinds of evidence. Freeze the actual
  // interval on each event so a later source refresh cannot reprice earlier reading.
  void record(String event,String before,String after,boolean earned,boolean undo){
    record(event,before,after,earned,undo,null);
  }
  void record(String event,String before,String after,boolean earned,boolean undo,Integer reported){
    if(!undo && !after.isBlank()&&!eligible(after))
      throw new IllegalArgumentException("Choose a chapter at or after the start of this pass.");
    reconcile(after);
    if(!undo){
      boolean ordered=!labels.isEmpty()&&ranked(before)&&ranked(after)&&ranked(start);
      BigDecimal from=numeric(before),to=numeric(after);
      String evidence=null;
      if(ordered){
        int first=Math.max(0,rank(start));
        int left=Math.max(first,offset(before)),right=Math.max(first,offset(after));
        from=BigDecimal.valueOf(left-first);
        to=BigDecimal.valueOf(right-first);
        if(earned&&right>left){
          try{evidence=JSON.writeValueAsString(labels.subList(left,right));}
          catch(Exception ex){throw new IllegalStateException("Unable to preserve the reading interval.",ex);}
        }
      }
      boolean comparable=from!=null&&to!=null;
      BigDecimal gain=earned&&comparable?to.subtract(from).max(ZERO):ZERO;
      if(reported!=null){
        BigDecimal amount=BigDecimal.valueOf(reported);
        if(!earned||reported<=0||!comparable||gain.compareTo(amount)<0)
          throw new IllegalArgumentException("Enter a positive count within the new reading range.");
        if(ordered && gain.compareTo(amount)!=0)
          throw new IllegalArgumentException("Use the chapter list or set a starting chapter first.");
        gain=amount;
        from=to.subtract(amount);
      }
      db.update("""
          update history set credit_from=?,credit_to=?,active_gain=?,activity_basis=?,credit_labels=?
          where entry_id=? and event_uid=?
          """,from,to,gain,earned&&gain.signum()>0?(ordered&&verified?"verified":"reported"):"correction",evidence,id,event);
      if(comparable && to.compareTo(from)>=0)return;
    }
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
