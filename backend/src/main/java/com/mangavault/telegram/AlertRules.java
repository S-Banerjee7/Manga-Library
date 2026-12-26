package com.mangavault.telegram;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** One union of sources for chapter alerts. Delivery permissions remain channel specific. */
final class AlertRules {
  static final List<String> STATES=List.of("Reading","Rereading","Plan to Read","On Hold","Completed","Unclassified");
  static final int FULL=8, ALL=(16<<STATES.size())-1;
  static int flag(int index){return 16<<index;}
  static int stateBit(Object state){
    int i=STATES.indexOf(Objects.toString(state,""));
    return i<0?0:flag(i);
  }
  static int toggle(int current,int saved,int bit){
    if(bit<=0 || bit>ALL || Integer.bitCount(bit)!=1)throw new IllegalArgumentException("Unknown alert list.");
    if(bit==FULL)return current==FULL?saved:FULL;
    return (current==FULL?saved:current)^bit;
  }
  static void toggle(JdbcTemplate db,long owner,int current,int bit){
    int saved=db.queryForObject("select saved_alerts from lily_preferences where owner=?",Integer.class,owner);
    select(db,owner,toggle(current,saved,bit));
  }
  static void select(JdbcTemplate db,long owner,int mask){
    if(mask<0 || mask>ALL || ((mask&FULL)!=0 && mask!=FULL))
      throw new IllegalArgumentException("Choose full library by itself.");
    // An inactive chat subscription must not replay the legacy website inbox on opt-in.
    if(mask!=0 && db.queryForObject("select alerts from lily_preferences where owner=?",Integer.class,owner)==0)
      db.update("update telegram_links set delivered=greatest(delivered,(select coalesce(max(id),0) from lily_inbox where owner=?)) where owner=?",owner,owner);
    // MySQL evaluates assignments left to right. Save the outgoing combination first.
    db.update("""
        update lily_preferences set saved_alerts=if(?=8 and alerts<>8,alerts,saved_alerts),
        alerts=?,shared_lists=true,alert_revision=alert_revision+1 where owner=?
        """,mask,mask,owner);
    // Legacy email scopes remain separate until explicitly changed in Gmail settings.
  }
  static int lock(JdbcTemplate db,long id){
    db.queryForObject("select id from accounts where id=? for update",Long.class,id);
    db.update("insert ignore into lily_preferences(owner) values(?)",id);
    return db.queryForObject("select alerts from lily_preferences where owner=? for update",Integer.class,id);
  }
  static boolean eligible(int mask,Map<String,Object> row) {
    if("Dropped".equals(row.get("status")) || Boolean.TRUE.equals(row.get("alerts_excluded")))return false;
    if((mask&AlertRules.stateBit(row.get("status")))!=0)return true;
    if(mask==8) return row.get("entry_id")!=null;
    return (mask&1)!=0 && LilyNews.num(row,"favorite")==1 || (mask&2)!=0 && LilyNews.num(row,"bookmark")==1
        || (mask&4)!=0 && LilyNews.num(row,"tracked")==1;
  }

  // Only application constants are interpolated. Used for both inbox and /latest, before LIMIT.
  static String matches(String mask){
    StringBuilder states=new StringBuilder("case e.status ");
    for(int i=0;i<STATES.size();i++) states.append("when '").append(STATES.get(i)).append("' then ").append(flag(i)).append(" ");
    return ("((M=8 and e.id is not null) or ((M & 1)>0 and coalesce(e.favorite,r.favorite,0))"+
        " or ((M & 2)>0 and (r.bookmark or e.local_bookmark)) or ((M & 4)>0 and t.entry_id is not null)"+
        " or ((M & ("+states+"else 0 end))>0))").replace("M",mask);
  }
}
