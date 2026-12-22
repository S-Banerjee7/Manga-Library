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
  static int toggle(int current,int bit){
    if(bit<=0 || bit>ALL || Integer.bitCount(bit)!=1)throw new IllegalArgumentException("Unknown alert list.");
    return bit==FULL?(current==FULL?0:FULL):(current&~FULL)^bit;
  }
  static void select(JdbcTemplate db,long owner,int mask){
    if(mask<0 || mask>ALL || ((mask&FULL)!=0 && mask!=FULL))
      throw new IllegalArgumentException("Choose full library by itself.");
    db.update("update lily_preferences set alerts=?,shared_lists=true where owner=?",mask,owner);
    db.update("update accounts set email_chapters='tracked' where id=? and email_chapters in ('favorites','library')",owner);
  }
  static int lock(JdbcTemplate db,long id){
    db.queryForObject("select id from accounts where id=? for update",Long.class,id);
    db.update("insert ignore into lily_preferences(owner) values(?)",id);
    return db.queryForObject("select alerts from lily_preferences where owner=? for update",Integer.class,id);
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
