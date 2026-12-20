package com.mangavault.telegram;

import static com.mangavault.telegram.TelegramBot.*;
import com.mangavault.library.Library;
import com.mangavault.metadata.Releases;
import com.mangavault.recovery.RecoveryService;
import java.util.*;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.*;

@Service
@RequiredArgsConstructor
class LilyMenu {
  final JdbcTemplate db;
  final LilyNews news;
  final Library library;
  final Releases releases;
  final RecoveryService recovery;

  private static String option(boolean selected,String name){return (selected?"✓ ":"○ ")+name;}
  Map<String,Object> alerts(long id,long chat,String arg){
    db.update("insert ignore into lily_preferences(owner) values(?)",id);
    if(arg.equals("general"))db.update("update accounts set general_lily=not general_lily where id=?",id);
    boolean general=db.queryForObject("select general_lily from accounts where id=?",Boolean.class,id);
    if(arg.matches("[1248]")){
      int bit=Integer.parseInt(arg);
      db.update("update lily_preferences set alerts=if(?=8,if(alerts=8,0,8),(alerts & 7) ^ ?) where owner=?",bit,bit,id);
    } else if(arg.equals("off"))db.update("update lily_preferences set alerts=0 where owner=?",id);
    else if(arg.equals("month"))db.update("update lily_preferences set monthly=not monthly where owner=?",id);
    var row=db.queryForMap("select alerts,monthly+0 reports from lily_preferences where owner=?",id);
    long mask=number(row,"alerts");
    return buttons(chat,"🔔 "+news.preferences(id)+"\nTap to toggle. Full library replaces the other lists. Both chats share settings.\nFor one title, try /latest Garden.",List.of(
      List.of(tap(option(general,"💬 General notifications"),"/alert general")),
      List.of(tap(option((mask&1)!=0,"Favorites"),"/alert 1"),tap(option((mask&2)!=0,"Bookmarks"),"/alert 2")),
      List.of(tap(option((mask&4)!=0,"Custom"),"/alert 4"),tap(option(mask==8,"Full library"),"/alert 8")),
      List.of(tap("Edit custom list","/tracking"),tap("Mute releases","/alert off")),
      List.of(tap(option(number(row,"reports")==1,"Monthly recap"),"/alert month"),tap("Check now","/latest"))));
  }

  Map<String,Object> track(long id,long chat,String arg){
    if(!arg.matches("[0-9]{1,18}"))return message(chat,"Use /library and open a title to change tracking.");
    long entry=Long.parseLong(arg);
    var row=library.one(id,entry);
    boolean added=db.update("delete from lily_tracking where entry_id=?",entry)==0;
    if(added)db.update("insert into lily_tracking values(?)",entry);
    return buttons(chat,(added?"⭐ Added to":"Removed from")+" custom list · "+row.get("title")+
        "\n"+news.preferences(id),List.of(List.of(tap("Custom list","/tracking"),tap("Alerts","/alerts"))));
  }

  static String shortTitle(Object value){
    String title=Objects.toString(value,"Title");
    return title.codePointCount(0,title.length())>40?title.substring(0,title.offsetByCodePoints(0,38))+"…":title;
  }
  static int page(String arg){return arg.matches("[0-9]{1,6}")?Integer.parseInt(arg):0;}
  Map<String,Object> browse(long id,long chat,String command,String arg){
    boolean custom=command.equals("/tracking");
    int p=page(arg);
    var shelf=library.list(id,Map.of("tracked",String.valueOf(custom),"page",""+p,"size","8","sort","Title"));
    var rows=new ArrayList<List<Map<String,String>>>();
    for(var row:shelf.rows()){
      String key=""+row.get("id");
      String chapter=Objects.toString(row.get("chapter"),"");
      var line=new ArrayList<Map<String,String>>();
      line.add(tap(shortTitle(row.get("title"))+" · "+(chapter.isEmpty()?"Unread":chapter),"/progress #"+key));
      if(custom)line.add(tap("Remove","/track "+key));
      rows.add(line);
    }
    var nav=new ArrayList<Map<String,String>>();
    if(p>0)nav.add(tap("← Previous",command+" "+(p-1)));
    if((p+1)*8<shelf.total())nav.add(tap("Next →",command+" "+(p+1)));
    if(!nav.isEmpty())rows.add(nav);
    if(custom)rows.add(List.of(tap("Browse library","/library"),tap("Alerts","/alerts")));
    return buttons(chat,(custom?"⭐ Custom tracking":"📚 My library")+" · "+shelf.total()+" titles · Page "+(p+1)+
        (custom?"\nOpen a library title and tap Custom tracking to add it.":"\nSelect a title for progress and reading options."),rows);
  }

  Map<String,Object> latest(long id,long chat,String arg){
    int p=page(arg.replaceFirst("^page:",""));
    int mask=db.queryForObject("select coalesce(max(alerts),0) from lily_preferences where owner=?",Integer.class,id);
    if(mask==0)return alerts(id,chat,"");
    String sql="""
      select w.entry_id,w.feed,coalesce(c.title,e.title) title,w.chapter,f.listed_label,f.problem
      from (
      """+LilyNews.WATCH+"""
      ) w left join entries e on e.id=w.entry_id
      left join catalogue c on c.id=coalesce(w.manga,e.manga)
      left join reader_marks r on r.manga=c.id and r.owner=w.owner
      left join lily_tracking t on t.entry_id=e.id
      left join release_feeds f on f.feed_key=w.feed
      where w.owner=? and ((?=8 and e.id is not null) or ((? & 1)>0 and coalesce(e.favorite,r.favorite,0))
        or ((? & 2)>0 and (r.bookmark or e.local_bookmark)) or ((? & 4)>0 and t.entry_id is not null))
      order by coalesce(e.favorite,r.favorite,0) desc,title,w.item limit 9 offset ?
      """;
    var list=db.queryForList(sql,id,mask,mask,mask,mask,p*8);
    var text=new StringBuilder("🔔 "+news.preferences(id)+"\nLatest saved listings · page "+(p+1)+"\n");
    int queued=0;
    for(var row:list.stream().limit(8).toList()){
      String label=(String)row.get("listed_label"),chapter=(String)row.get("chapter");
      if(releases.requestCheck((String)row.get("feed")))queued++;
      String state=row.get("problem")!=null?"Check failed":label==null?"No listing":
        "Ch. "+label+(Releases.compare(label,chapter)<0?" · source behind":Releases.compare(label,chapter)==0?" · caught up":"");
      text.append("\n").append(shortTitle(row.get("title"))).append(" · ").append(state);
    }
    if(list.isEmpty())text.append("\nNo titles here yet. Try another alert selection.");
    text.append("\n\nChecks requested for ").append(queued).append(" supported feeds on this page. Recent results may be cached. Try /latest Garden for one title.");
    var nav=new ArrayList<Map<String,String>>();
    if(p>0)nav.add(tap("Previous","/latest page:"+(p-1)));
    nav.add(tap("Refresh","/latest page:"+p));
    if(list.size()>8)nav.add(tap("Next →","/latest page:"+(p+1)));
    return buttons(chat,text.toString(),List.of(nav,List.of(tap("Change alerts","/alerts"))));
  }

  Map<String,Object> backup(long id,long chat,String command,String arg){
    if(!command.equals("/backup") && !command.equals("/runbackup"))return message(chat,recovery.report(command));
    if(!recovery.configured())return message(chat,"Configure independent storage and the offline key first.");
    if(command.equals("/backup")){
      String code=nonce();
      db.update("update telegram_links set backup_nonce=?,backup_until=timestampadd(minute,2,now()) where chat_id=?",code,chat);
      return buttons(chat,"Create a full encrypted database backup? A verified copy may retire the oldest backup. Confirm within two minutes.",
        List.of(List.of(tap("Create backup","/runbackup "+code),tap("Cancel","/cancel"))));
    }
    if(db.update("update telegram_links set backup_nonce=null,backup_until=null where chat_id=? and owner=? and backup_nonce=? and backup_until>now()",chat,id,arg)!=1)
      return message(chat,"This confirmation expired. Start again with /backup.");
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
      public void afterCommit(){
        Thread.startVirtualThread(()->{
          Consumer<String> reply=result->{
            if(db.queryForObject("select count(*) from accounts where id=? and role='ADMIN' and not banned",Integer.class,id)==1)
              news.send(id,chat,message(chat,result));
          };
          if(!recovery.start(id,"Telegram",reply))reply.accept("Backup already running or unavailable. Try /backupstatus.");
        });
      }
    });
    return message(chat,"🗄 Backup requested. I’ll send the result here. Check /backupstatus for progress.");
  }
}
