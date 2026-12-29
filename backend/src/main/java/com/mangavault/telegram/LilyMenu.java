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
    int current=AlertRules.lock(db,id);
    long revision=db.queryForObject("select alert_revision from lily_preferences where owner=?",Long.class,id);
    if(arg.contains("@")){
      String[] signed=arg.split("@",-1);
      if(signed.length!=2 || !signed[1].equals(Long.toString(revision)))arg="";
      else arg=signed[0];
    }
    boolean chapters=db.queryForObject("select chat_chapters from accounts where id=?",Boolean.class,id);
    if(arg.equals("chapters"))Topics.chapters(db,id,chapters=!chapters);
    if(arg.equals("general"))db.update("update notifications set chat_ok=false where owner=? and topic=0",id);
    if(arg.equals("general"))db.update("update accounts set general_lily=not general_lily where id=?",id);
    boolean general=db.queryForObject("select general_lily from accounts where id=?",Boolean.class,id);
    boolean status=arg.equals("states");
    if(arg.matches("[0-9]{1,3}")){
      int bit=Integer.parseInt(arg);
      AlertRules.toggle(db,id,current,bit);
      status=bit>=16;
    } else if(arg.equals("off"))AlertRules.select(db,id,0);
    else if(arg.equals("month"))db.update("update lily_preferences set monthly=not monthly where owner=?",id);
    else if(arg.matches("details [0-9]{1,6}"))return details(id,chat,Integer.parseInt(arg.substring(8)));
    if(arg.equals("month")||arg.equals("general")||arg.equals("chapters"))
      db.update("update lily_preferences set alert_revision=alert_revision+1 where owner=?",id);
    var row=db.queryForMap("select alerts,monthly+0 reports,alert_revision from lily_preferences where owner=?",id);
    String stamp="@"+number(row,"alert_revision");
    long mask=number(row,"alerts");
    if(status){
      var keys=new ArrayList<List<Map<String,String>>>();
      for(int i=0;i<AlertRules.STATES.size();i++){
        if(i%2==0)keys.add(new ArrayList<>());
        int bit=AlertRules.flag(i);
        keys.getLast().add(tap(option((mask&bit)!=0,AlertRules.STATES.get(i)),"/alert "+bit+stamp));
      }
      keys.add(List.of(tap("← Alerts","/alerts")));
      return buttons(chat,"🔔 "+news.preferences(id)+"\nChoose any statuses or turn all off. Dropped titles stay silent.",keys);
    }
    return buttons(chat,"🔔 "+news.preferences(id)+"\nShared lists apply to the site, linked chats and shared-list email. Full library remembers your previous choices. Muted titles skip chapter alerts.\nFor one title, try /latest Garden.",List.of(
      List.of(tap(option(chapters,"Telegram chapters"),"/alert chapters"+stamp)),
      List.of(tap(option(general,"💬 General notifications"),"/alert general"+stamp)),
      List.of(tap(option((mask&1)!=0,"Favorites"),"/alert 1"+stamp),tap(option((mask&2)!=0,"Bookmarks"),"/alert 2"+stamp)),
      List.of(tap(option((mask&4)!=0,"Custom"),"/alert 4"+stamp),tap(option(mask==8,"Full library"),"/alert 8"+stamp)),
      List.of(tap(option(mask>=16,"By status"),"/alert states"),tap("Alert details","/alert details 0")),
      List.of(tap("Edit custom list","/tracking"),tap("Mute releases","/alert off"+stamp)),
      List.of(tap(option(number(row,"reports")==1,"Monthly recap"),"/alert month"+stamp),tap("Check now","/latest"))));
  }

  private Map<String,Object> details(long id,long chat,int page){
    var prefs=db.queryForMap("""
        select a.email_chapters,a.chat_chapters+0 chapter_delivery,a.mail_topics,a.chat_topics,l.paused+0 paused,p.monthly+0 monthly,
          p.shared_lists+0 shared_lists,p.alerts,p.saved_alerts
        from accounts a join telegram_links l on l.owner=a.id join lily_preferences p on p.owner=a.id
        where a.id=? and l.chat_id=?
        """,id,chat);
    var out=new StringBuilder("🔔 "+news.preferences(id));
    if(number(prefs,"shared_lists")==0 && number(prefs,"alerts")==0)out.append("\nWebsite inbox · library until lists are changed");
    if(number(prefs,"alerts")==8)out.append("\nAfter Full library · ").append(LilyNews.describe((int)number(prefs,"saved_alerts")));
    out.append("\nMuted titles · ").append(db.queryForObject("select count(*) from entries where owner=? and alerts_excluded",Long.class,id));
    out.append("\nChapter email · ").append("tracked".equals(prefs.get("email_chapters"))?"shared lists":prefs.get("email_chapters"))
       .append("\nThis chat · ").append(number(prefs,"paused")==1?"paused":"active")
       .append(" · Telegram chapters ").append(number(prefs,"chapter_delivery")==1?"on":"off")
       .append(" · Monthly recap ").append(number(prefs,"monthly")==1?"on":"off");
    for(String channel:List.of("chat","mail")){
      long bits=number(prefs,channel+"_topics");
      var labels=List.of("Resumed","Hiatus","Cancelled","Finished","Upcoming","Year in review","Replies");
      var selected=new ArrayList<String>();
      for(int i=0;i<labels.size();i++)if((bits&(1<<i))!=0)selected.add(labels.get(i));
      out.append("\n").append(channel.equals("chat")?"Telegram":"Gmail").append(" · ").append(selected.isEmpty()?"no topics":String.join(", ",selected));
    }
    var titles=db.queryForList("""
        select coalesce(c.title,e.title) title,e.status,e.alerts_excluded+0 excluded,(t.entry_id is not null)+0 custom
        from entries e left join catalogue c on c.id=e.manga left join lily_tracking t on t.entry_id=e.id
        where e.owner=? and (e.alerts_excluded or t.entry_id is not null)
        order by excluded desc,title,e.id limit 11 offset ?
        """,id,page*10);
    out.append("\n\nCustom list and website exclusions · ").append(page+1);
    if(titles.isEmpty())out.append("\nNone");
    for(var item:titles.stream().limit(10).toList()){
      out.append("\n").append(number(item,"excluded")==1?"Muted":"Custom");
      if(number(item,"excluded")==1 && number(item,"custom")==1)out.append(" · Custom");
      out.append(" · ").append(shortTitle(item.get("title"))).append(" · ").append(item.get("status"));
    }
    out.append("\nMuted titles skip chapters. Dropped titles also skip replies. Edit exclusions on the website.");
    var keys=new ArrayList<List<Map<String,String>>>();
    var nav=new ArrayList<Map<String,String>>();
    if(page>0)nav.add(tap("Previous","/alert details "+(page-1)));
    if(titles.size()>10)nav.add(tap("Next","/alert details "+(page+1)));
    if(!nav.isEmpty())keys.add(nav);
    keys.add(List.of(tap("← Alerts","/alerts")));
    return buttons(chat,out.toString(),keys);
  }

  Map<String,Object> track(long id,long chat,String arg){
    AlertRules.lock(db,id);
    long revision=db.queryForObject("select alert_revision from lily_preferences where owner=?",Long.class,id);
    if(arg.contains("@")){
      String[] parts=arg.split("@",-1);
      if(parts.length!=2 || !parts[1].equals(Long.toString(revision)))return details(id,chat,0);
      arg=parts[0];
    }
    if(!arg.matches("[0-9]{1,18}"))return message(chat,"Use /library and open a title to change tracking.");
    long entry=Long.parseLong(arg);
    var row=library.one(id,entry);
    boolean added=db.update("delete from lily_tracking where entry_id=?",entry)==0;
    if(added)db.update("insert into lily_tracking values(?)",entry);
    db.update("update lily_preferences set alert_revision=alert_revision+1 where owner=?",id);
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
    if(mask==0)return buttons(chat,"Chapter tracking is off. Choose titles in Alerts or use /latest Garden to check one title.",
        List.of(List.of(tap("Choose alerts","/alerts"))));
    String sql="""
      select w.entry_id,w.feed,coalesce(c.title,e.title) title,w.chapter,f.listed_label,f.problem
      from (
      """+LilyNews.WATCH+"""
      ) w left join entries e on e.id=w.entry_id
      left join catalogue c on c.id=coalesce(w.manga,e.manga)
      left join reader_marks r on r.manga=c.id and r.owner=w.owner
      left join lily_tracking t on t.entry_id=e.id
      left join release_feeds f on f.feed_key=w.feed
      join lily_preferences p on p.owner=w.owner
      where w.owner=? and
      """+AlertRules.matches("p.alerts")+" "+"""
      order by coalesce(e.favorite,r.favorite,0) desc,title,w.item limit 9 offset ?
      """;
    var list=db.queryForList(sql,id,p*8);
    var text=new StringBuilder("🔔 "+news.preferences(id)+"\nLatest chapter releases · tracked titles · page "+(p+1)+"\n");
    int queued=0;
    for(var row:list.stream().limit(8).toList()){
      String label=(String)row.get("listed_label"),chapter=(String)row.get("chapter");
      if(releases.requestCheck((String)row.get("feed")))queued++;
      String state=row.get("problem")!=null?(label==null?"Check failed":"Last known · Ch. "+label+" · check failed"):label==null?"No listing":
        chapter==null || chapter.isBlank()?"Ch. "+label:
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
          if(!recovery.start(id,"Telegram",unused->{}))reply.accept("Backup already running or unavailable. Try /backupstatus.");
        });
      }
    });
    return message(chat,"🗄 Backup requested. See the admin inbox for the result. Check /backupstatus for progress.");
  }
}
