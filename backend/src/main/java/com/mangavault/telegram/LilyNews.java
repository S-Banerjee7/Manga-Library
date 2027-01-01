package com.mangavault.telegram;

import com.mangavault.auth.ReaderTime;

import com.mangavault.auth.Owner;
import com.mangavault.common.WorkWindow;
import com.mangavault.library.Library;
import com.mangavault.metadata.LilySources;
import com.mangavault.metadata.Releases;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class LilyNews {
  @org.springframework.beans.factory.annotation.Autowired ReadingDelivery delivery;
  final Owner owner;
  final CalendarReport calendar;
  final JdbcTemplate db;
  final WorkWindow window;
  final Library library;
  final TelegramGateway gateway;
  final LilySources sources;
  final TransactionTemplate tx;
  final com.mangavault.auth.Mail mail;
  final java.util.concurrent.atomic.AtomicBoolean emailing=new java.util.concurrent.atomic.AtomicBoolean();

  static String conversation(Map<String,Object> item){
    if(item.get("reply_id")==null)return "";
    return "/updates?reply="+item.get("reply_id")+"&series="+Objects.toString(item.get("reply_series"),"0")+
        (item.get("reply_series")==null?"&entry="+item.get("target"):"");
  }

  void sendMail(){
    if(!mail.ready()||!emailing.compareAndSet(false,true))return;
    Thread.startVirtualThread(()->{
      try{
        for(var user:db.queryForList("""
          select a.id,a.verified_email,a.mail_topics,a.mail_year,a.email_general+0 general,a.email_chapters,a.email_notice_id,a.email_release_id,
            coalesce(p.alerts,0) mask from accounts a left join lily_preferences p on p.owner=a.id
          where a.verified_email is not null and not a.banned and (a.email_general or a.mail_topics<>0 or a.email_chapters<>'off')
            and (a.email_retry is null or a.email_retry<=now())
          """)){
          try{digest(user);annualMail(user);}
          catch(Exception unavailable){
            db.update("update accounts set email_retry=timestampadd(minute,30,now()) where id=?",user.get("id"));
          }
        }
      }finally{emailing.set(false);}
    });
  }

  // Track each delivery stream independently. No older alerts when a reader opts in.
  public void digest(Map<String,Object> user)throws Exception{
    long id=num(user,"id"),note=num(user,"email_notice_id"),release=num(user,"email_release_id");
    String recipient=(String)user.get("verified_email"),scope=(String)user.get("email_chapters");
    var content=new StringBuilder();
    var included=new HashSet<Long>();
    var chapters=new HashSet<Long>();
    int topics=((Number)user.getOrDefault("mail_topics",0)).intValue();
    if(num(user,"general")==1||topics!=0){
      for(var item:db.queryForList("select id,message,reply_id,reply_series,target,topic,mail_ok+0 permitted from notifications n where not n.reading_event and owner=? and not exists (select 1 from entries d where d.owner=n.owner and (d.id=n.target or d.manga=n.reply_series) and d.status='Dropped') and id>? order by id limit 12",id,note)){
        note=num(item,"id");
        int bit=(int)num(item,"topic");
        if(bit==0?num(user,"general")==0||num(item,"permitted")==0:(topics&bit)==0||num(item,"permitted")==0)continue;
        if(item.get("target")!=null)included.add(num(item,"target"));
        if(content.isEmpty())content.append("FROM THE LIBRARY DESK\n");
        content.append("• ").append(safeText(item.get("message"))).append("\n");
        if(bit!=0&&bit!=64)content.append("The catalogue reports a publication change. Your reading status and progress are unchanged.\n");
        if(item.get("reply_id")!=null)content.append(mail.site()).append(conversation(item)).append("\n");
        else if(item.get("target")!=null)content.append(mail.site()).append("/title/").append(item.get("target")).append(bit==64?"#discussion\n":"\n");
      }
    }
    int mask=switch(scope){case "library"->8;case "favorites"->1;case "tracked"->(int)num(user,"mask");default->0;};
    boolean heading=false;
    if(!scope.equals("off")){
      for(var item:db.queryForList(ITEMS+" and not n.routed and n.id>? and not n.dismissed order by n.id limit 24",id,release)){
        release=num(item,"id");
        String label=(String)item.get("label");
        if(!eligible(mask,item)||Releases.compare(label,(String)item.get("chapter"))<=0)continue;
        chapters.add(num(item,"id"));
        if(!heading){content.append("\nNEW ON YOUR SHELVES\n");heading=true;}
        content.append("• ").append(safeText(item.get("title"))).append(" · Chapter ").append(safeText(label)).append("\n");
        if(item.get("entry_id")!=null)content.append(mail.site()).append("/title/").append(item.get("entry_id")).append("\n");
        else content.append(mail.site()).append("/bookmarks\n");
      }
    }
    if(note==num(user,"email_notice_id")&&release==num(user,"email_release_id"))return;
    Object[] expected={id,recipient,topics,user.get("general"),scope,user.get("email_notice_id"),user.get("email_release_id")};
    String where=" where id=? and verified_email=? and mail_topics=? and email_general=? and email_chapters=? and email_notice_id=? and email_release_id=? and not banned";
    if(!content.isEmpty()){
      if(db.queryForObject("select count(*) from accounts"+where,Integer.class,expected)!=1)return;
      // Retry on the next pass with a fresh item list if a reader just dropped a title.
      if(!included.isEmpty()){
        List<Object> args=new ArrayList<>(included);
        args.add(id);
        if(db.queryForObject("select count(*) from entries where id in ("+
            String.join(",",Collections.nCopies(included.size(),"?"))+") and owner=? and status<>'Dropped'",
            Integer.class,args.toArray())!=included.size())return;
      }
      for(long item:chapters){
        var check=db.queryForList(ITEMS+" and n.id=?",id,item);
        if(check.isEmpty() || !eligible(mask,check.getFirst()))return;
      }
      if(scope.equals("tracked") && db.queryForObject("select coalesce(max(alerts),0) from lily_preferences where owner=?",Integer.class,id)!=mask)return;
      mail.digest(recipient,content.toString());
    }
    db.update("update accounts set email_notice_id=?,email_release_id=?,email_retry=null"+where,
      note,release,id,recipient,topics,user.get("general"),scope,user.get("email_notice_id"),user.get("email_release_id"));
  }
  void annualMail(Map<String,Object> user)throws Exception{
    long id=num(user,"id");
    int year=Year.now(ReaderTime.zone(db,id)).getValue()-1;
    if((num(user,"mail_topics")&Topics.YEAR)==0||num(user,"mail_year")>=year)return;
    String recipient=(String)user.get("verified_email");
    String body=calendar.annual(id,year,true);
    String where=" where id=? and verified_email=? and (mail_topics & 32)<>0 and mail_year<? and not banned";
    if(db.queryForObject("select count(*) from accounts"+where,Integer.class,id,recipient,year)!=1)return;
    mail.digest(recipient,body);
    db.update("update accounts set mail_year=?,email_retry=null"+where,year,id,recipient,year);
  }
  static String safeText(Object value){
    return Objects.toString(value,"").replaceAll("[\\p{Cntrl}]"," ").replaceAll("(?i)(https?://|www\\.)\\S+","[link omitted]");
  }


  // Watch listed numeric releases. Totals alone can include extras, so never announce them.
  static final String WATCH = """
      select e.owner,concat('e',e.id) item,e.id entry_id,null manga,e.chapter,
        coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id)) feed from entries e left join catalogue c on c.id=e.manga
        where e.status<>'Dropped' and not e.alerts_excluded
      union all
      select r.owner,concat('m',r.manga),null,r.manga,'',coalesce(c.managed_feed,concat('mu:',c.mu_id))
        from reader_marks r join catalogue c on c.id=r.manga join lily_preferences p on p.owner=r.owner
        where ((r.favorite and (p.alerts & 1)>0) or (r.bookmark and (p.alerts & 2)>0))
        and not exists(select 1 from entries e where e.owner=r.owner and e.manga=r.manga)
      """;
  static final String WATCHED=" from ("+WATCH+") w join release_feeds f on f.feed_key=w.feed ";
  static final String VALID=" f.listed_label is not null and f.problem is null and w.feed not like 'local:%' ";

  // Keep learning the feed baseline even when all shared lists are off. Do not enqueue
  // old releases for a later opt-in. Legacy mail lists remain independent until converted.
  static final String INCLUDED="(case when coalesce(p.alerts,0)=0 and not coalesce(p.shared_lists,0) "+
      "then e.id is not null else "+AlertRules.matches("p.alerts")+" end)";
  static final String RECORD="""
      insert into lily_inbox(owner,entry_id,manga,feed,label)
      select a.id,e.id,?,?,? from accounts a
      left join entries e on e.owner=a.id and e.id=?
      left join lily_preferences p on p.owner=a.id
      left join lily_tracking t on t.entry_id=e.id
      left join reader_marks r on r.owner=a.id and r.manga=coalesce(e.manga,?)
      where a.id=? and (e.id is not null or ? is not null)
        and (e.id is null or (e.status<>'Dropped' and not e.alerts_excluded))
        and ( (a.email_chapters='library' and e.id is not null)
           or (a.email_chapters='favorites' and coalesce(e.favorite,r.favorite,0))
           or
      """+INCLUDED+")";

  public void collect() {
    tx.executeWithoutResult(status->{
      db.update("insert ignore into lily_milestones(owner,item,feed,label) select w.owner,w.item,w.feed,f.listed_label"
          +WATCHED+"where "+VALID);
      var changes=db.queryForList("select w.*,f.listed_label,b.label prior,b.feed oldfeed"+WATCHED+
          "join lily_milestones b on b.owner=w.owner and b.item=w.item where "+VALID+
          "and (b.feed<>w.feed or b.label<>f.listed_label)");
      for(var row:changes) {
        String label=(String)row.get("listed_label"),prior=(String)row.get("prior");
        boolean same=row.get("feed").equals(row.get("oldfeed"));
        if(same && Releases.compare(label,prior)<=0) continue;
        int changed=db.update("update lily_milestones set label=?,feed=? where owner=? and item=? and label=? and feed=?",
            label,row.get("feed"),row.get("owner"),row.get("item"),prior,row.get("oldfeed"));
        if(changed==0 || !same || Releases.compare(label,(String)row.get("chapter"))<=0) continue;
        int inserted=db.update(RECORD,row.get("manga"),row.get("feed"),label,row.get("entry_id"),
            row.get("manga"),row.get("owner"),row.get("manga"));
        if(inserted==1)delivery.release(num(row,"owner"),db.queryForObject("select last_insert_id()",Long.class));
      }
      db.update("delete b from lily_milestones b left join ("+WATCH+") w on w.owner=b.owner and w.item=b.item where w.item is null");
      db.update("delete from lily_inbox where created<timestampadd(day,-45,now())");
      db.update("delete from notifications where created<timestampadd(day,-45,now()) limit 200");
      db.update("delete from lily_events where created<timestampadd(day,-30,now())");
    });
  }

  static final String ITEMS="""
      select n.id,n.entry_id,n.feed,n.label,n.created,n.opened+0 opened,coalesce(c.title,e.title) title,
       coalesce(e.favorite,r.favorite,0)+0 favorite,(coalesce(e.local_bookmark,0) or coalesce(r.bookmark,0))+0 bookmark,
       (t.entry_id is not null) tracked,e.chapter,e.status,c.url,max(n.id) over() as through_id
      from lily_inbox n left join entries e on e.id=n.entry_id and e.owner=n.owner
      left join catalogue c on c.id=coalesce(e.manga,n.manga)
      left join reader_marks r on r.owner=n.owner and r.manga=c.id
      left join lily_tracking t on t.entry_id=n.entry_id
      where n.owner=? and not n.dismissed and (e.id is null or (e.status<>'Dropped' and not e.alerts_excluded))
        and not exists(select 1 from entries d where d.owner=n.owner and d.manga=n.manga)
        and n.feed=coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id))
      """;

  @GetMapping("/api/notices")
  Object notices(){
    long id=owner.id();
    var result=db.queryForMap("select general_lily+0 general,swipe+0 swipe,inbox_tab tab from accounts where id=?",id);
    result.put("items",db.queryForList("select id,message,reply_id,reply_series,target,topic,departure_id,created,opened+0 opened,max(id) over() as through_id from notifications n where n.web_visible and owner=? and not exists (select 1 from entries d where d.owner=n.owner and (d.id=n.target or d.manga=n.reply_series) and d.status='Dropped') order by id desc limit 60",id));
    return result;
  }
  @PostMapping("/api/notices")
  void changeNotice(@RequestParam String action,@RequestParam(defaultValue="0") long item){
    long id=owner.id();
    switch(action){
      case "clear-general","clear-updates","clear-favorites" -> tx.executeWithoutResult(ignored->clear(id,action,item));
      case "general","updates" -> db.update("update accounts set inbox_tab=? where id=?",action,id);
      case "swipe" -> db.update("update accounts set swipe=? where id=?",item==1,id);
      case "delivery" -> tx.executeWithoutResult(ignored->{
        AlertRules.lock(db,id);
        Topics.requireChat(db,gateway,id);
        if(item==1)db.update("update notifications set chat_ok=false where owner=? and topic=0",id);
        db.update("update accounts set general_lily=? where id=?",item==1,id);
        db.update("update lily_preferences set alert_revision=alert_revision+1 where owner=?",id);
      });
      case "dismiss" -> db.update("delete from notifications where id=? and owner=?",item,id);
      case "release" -> db.update("update lily_inbox set dismissed=true,opened=true where id=? and owner=?",item,id);
      case "read" -> db.update("update notifications set opened=true where id<=? and owner=?",item,id);
      case "open" -> db.update("update notifications set opened=true where id=? and owner=?",item,id);
      case "seen" -> db.update("update lily_inbox set opened=true where id=? and owner=?",item,id);
      default -> throw new IllegalArgumentException();
    }
  }

  static final String VISIBLE=ITEMS+" and n.web_visible and (select "+INCLUDED+" from accounts a left join lily_preferences p "+
      "on p.owner=a.id where a.id=n.owner) ";

  @GetMapping("/api/inbox")
  List<Map<String,Object>> inbox() {
    return db.queryForList(VISIBLE+" order by n.opened,favorite desc,n.id desc limit 60",owner.id());
  }

  // Freeze exact membership before writes. A delayed retry keeps the original server watermark.
  void clear(long id,String scope,long through){
    if(through<1)throw new IllegalArgumentException("Refresh the inbox.");
    boolean general=scope.equals("clear-general");
    String snapshot=general
        ?"select n.id from notifications n where n.web_visible and n.owner=? and n.id<=? and not exists "+
          "(select 1 from entries d where d.owner=n.owner and (d.id=n.target or d.manga=n.reply_series) and d.status='Dropped')"
        :"select id from ("+VISIBLE+" and n.id<=?) visible_items"+(scope.equals("clear-favorites")?" where favorite=1":"");
    var ids=db.queryForList(snapshot,Long.class,id,through);
    applyToSnapshot(id,ids,general?"delete from notifications":"update lily_inbox set dismissed=true,opened=true");
  }

  private void applyToSnapshot(long id,List<Long> ids,String change){
    for(int i=0;i<ids.size();i+=500){
      List<Object> args=new ArrayList<>(ids.subList(i,Math.min(i+500,ids.size())));
      String marks=String.join(",",Collections.nCopies(args.size(),"?"));
      args.add(id);
      db.update(change+" where id in ("+marks+") and owner=?",args.toArray());
    }
  }

  @PostMapping("/api/inbox/read")
  void read(@RequestParam long through,@RequestParam(defaultValue="false") boolean favorites) {
    tx.executeWithoutResult(status->{
      long id=owner.id();
      var ids=db.queryForList("select id from ("+VISIBLE+" and n.id<=?) reader_items"+
          (favorites?" where favorite=1":""),Long.class,id,through);
      applyToSnapshot(id,ids,"update lily_inbox set opened=true");
    });
  }

  String weekly(long id) {return calendar.weekly(id);}

  String preferences(long id) {
    int mask=db.queryForObject("select coalesce(max(alerts),0) from lily_preferences where owner=?",Integer.class,id);
    return describe(mask);
  }
  static String describe(int mask){
    if(mask==0) return "Release alerts are off.";
    if(mask==8) return "Watching your whole library.";
    List<String> choices=new ArrayList<>();
    if((mask&1)>0) choices.add("favorites");
    if((mask&2)>0) choices.add("bookmarks");
    if((mask&4)>0) choices.add("custom titles");
    for(int i=0;i<AlertRules.STATES.size();i++) if((mask&AlertRules.flag(i))!=0)choices.add(AlertRules.STATES.get(i));
    return "Watching "+String.join(", ",choices)+".";
  }

  record Summary(BigDecimal gain,int edits,List<String> titles,int days) {}
  Summary stats(long id,YearMonth month) {
    ZoneId zone=ReaderTime.zone(db,id);
    var rows=db.queryForList("""
        select h.report_day,h.active_gain,h.source,h.previous,h.current_label,unix_timestamp(h.happened) stamp,e.id,coalesce(c.title,e.title) title
        from history h join entries e on e.id=h.entry_id left join catalogue c on c.id=e.manga
        where e.owner=? and h.source in ('manual','first','reread') and (h.active_gain is null or h.active_gain>0) and h.undone=false and ((h.report_day is null and h.happened>=from_unixtime(?)
        and h.happened<from_unixtime(?)) or h.report_day between ? and ?) order by h.happened
        """,id,month.atDay(1).atStartOfDay(zone).toEpochSecond(),
        month.plusMonths(1).atDay(1).atStartOfDay(zone).toEpochSecond(),month.atDay(1),month.atEndOfMonth());
    BigDecimal gain=BigDecimal.ZERO;
    var titles=new LinkedHashMap<Object,String>();
    Set<LocalDate> days=new HashSet<>();
    for(var row:rows) {
      gain=gain.add(row.get("active_gain") instanceof BigDecimal actual?actual:Releases.recordedGain((String)row.get("source"),(String)row.get("previous"),(String)row.get("current_label")));
      String title=(String)row.get("title");
      titles.put(row.get("id"),title.substring(0,Math.min(title.length(),90))+" · "+row.get("current_label"));
      days.add(row.get("report_day")!=null?LocalDate.parse(row.get("report_day").toString()):Instant.ofEpochSecond(((Number)row.get("stamp")).longValue()).atZone(zone).toLocalDate());
    }
    return new Summary(gain,rows.size(),new ArrayList<>(titles.values()),days.size());
  }

  String recap(long id,YearMonth month) {
    var s=stats(id,month);
    var today=LocalDate.now(ReaderTime.zone(db,id));
    boolean current=YearMonth.from(today).equals(month);
    var prior=month.minusMonths(1);
    var end=current?CalendarReport.comparableEnd(month.atDay(1),prior.atDay(1),today):prior.atEndOfMonth();
    var previous=current?calendar.read(id,List.of(new CalendarReport.Period("Month",month.atDay(1),prior.atDay(1))),
        today.plusDays(1),false).getFirst().before().gain:stats(id,prior).gain;
    var diff=s.gain.subtract(previous);
    return "📚 Your reading month · "+month+"\n"+s.days+" active days · "+s.titles.size()+" titles · "+s.edits+" updates\n"+
        "Chapter gain · "+s.gain.toPlainString()+" ("+(diff.signum()==0?"same as":diff.abs().toPlainString()+
        (diff.signum()>0?" more than":" less than"))+" last month · "+prior.atDay(1)+" – "+end+")\n"+
        "\n"+
        String.join("\n",s.titles.stream().limit(12).toList())+(s.titles.size()>12?"\n… and "+(s.titles.size()-12)+" more":"")+
        "\n\n🌿 Every chapter at your own pace.";
  }

  static long num(Map<String,Object> row,String key) {Object v=row.get(key); return v instanceof Boolean b ? (b?1:0) : ((Number)v).longValue();}
  static boolean eligible(int mask,Map<String,Object> row) {
    return AlertRules.eligible(mask,row);
  }

  @Scheduled(initialDelay=12000,fixedDelay=60000)
  public void sweep() {
    if(window.idle()) return;
    holdWhenDue();
    collect();
    sendMail();
    delivery.sweep();
    if(gateway.username==null) return;
    var links=db.queryForList("""
        select l.*,a.chat_chapters+0 chapter_delivery,a.chat_topics,a.general_lily+0 general,l.menu_set+0 ready_menu,a.role,coalesce(p.monthly,1)+0 reports,coalesce(p.alerts,0) mask
        from telegram_links l join accounts a on a.id=l.owner left join lily_preferences p on p.owner=l.owner
        where l.chat_id is not null and not l.paused and not a.banned and coalesce(p.blocked,0)=0
        """);
    for(var link:links) {
      try { deliver(link); }
      catch(RuntimeException ex) {
        db.update("update telegram_links set delivery_error=true where chat_id=?",link.get("chat_id"));
      }
    }
  }

  private Instant nextHold=Instant.MIN;
  private void holdWhenDue(){
    if(Instant.now().isBefore(nextHold)) return;
    library.holdInactive();
    nextHold=Instant.now().plusSeconds(3600);
  }

  // Republish once per deployment and after a role change, even for existing chats.
  private final com.github.benmanes.caffeine.cache.Cache<Long,String> publishedMenus=
      com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumSize(256).build();

  void deliver(Map<String,Object> link) {
    long id=num(link,"owner"),chat=num(link,"chat_id");
    String role=Objects.toString(link.get("role"),"");
    if((num(link,"ready_menu")==0 || !role.equals(publishedMenus.getIfPresent(chat))) && gateway.menu(chat,role)) {
      publishedMenus.put(chat,role);
      db.update("update telegram_links set menu_set=true where owner=? and chat_id=?",id,chat);
    }
    long through=num(link,"general_through");
    for(var item:db.queryForList("select id,message,reply_id,reply_series,target,topic,chat_ok+0 permitted from notifications n where not n.reading_event and owner=? and not exists (select 1 from entries d where d.owner=n.owner and (d.id=n.target or d.manga=n.reply_series) and d.status='Dropped') and id>? order by id limit 5",id,through)){
      int bit=(int)num(item,"topic");
      boolean enabled=bit==0?num(link,"general")==1&&num(item,"permitted")==1:(num(link,"chat_topics")&bit)!=0&&num(item,"permitted")==1;
      if(enabled && !send(id,chat,TelegramBot.message(chat,"💬 "+item.get("message")+(item.get("reply_id")==null?"":"\n"+gateway.site+conversation(item)))))return;
      db.update("update telegram_links set general_through=greatest(general_through,?) where owner=? and chat_id=?",item.get("id"),id,chat);
    }
    int year=Year.now(ReaderTime.zone(db,id)).getValue()-1;
    if((num(link,"chat_topics")&Topics.YEAR)!=0&&num(link,"chat_year")<year){
      if(num(link,"chat_year")>0&&!send(id,chat,TelegramBot.message(chat,"📚 "+calendar.annual(id,year,false))))return;
      db.update("update telegram_links set chat_year=? where owner=? and chat_id=?",year,id,chat);
    }
    YearMonth month=YearMonth.now(ReaderTime.zone(db,id)).minusMonths(1);
    if(num(link,"reports")==1 && month.toString().compareTo(Objects.toString(link.get("last_report"),""))>0) {
      if(link.get("last_report")!=null && !send(id,chat,TelegramBot.message(chat,recap(id,month)))) return;
      db.update("update telegram_links set last_report=? where owner=? and chat_id=?",month.toString(),id,chat);
    }
    if(link.containsKey("chapter_delivery") && num(link,"chapter_delivery")==0)return;
    int sent=0;
    for(var item:db.queryForList(ITEMS+" and not n.routed and n.id>? and n.created>=? order by n.id limit 40",
          id,link.get("delivered"),link.get("connected"))) {
      String label=(String)item.get("label");
      if(eligible((int)num(link,"mask"),item) && Releases.compare(label,(String)item.get("chapter"))>0) {
        Map<String,Object> entry=new HashMap<>();
        entry.put("feed",item.get("feed"));
        if(item.get("entry_id")!=null) entry=library.one(id,num(item,"entry_id"));
        var buttons=sources.links(entry,label,false);
        if(buttons.isEmpty() && item.get("entry_id")!=null) buttons=sources.links(entry,label,true);
        if(item.get("entry_id")!=null) {
          String key="#"+item.get("entry_id");
          buttons.add(List.of(TelegramBot.tap("Choose reader","/chapter "+key+" "+label),
              TelegramBot.tap("Check progress","/progress "+key)));
          buttons.add(List.of(Map.of("text","Title & source settings","url",gateway.site+"/title/"+item.get("entry_id"))));
        } else if(Objects.toString(item.get("url"),"").startsWith("https://"))
          buttons.add(List.of(Map.of("text","Series details","url",item.get("url").toString())));
        // Reader links may have required network work. Recheck dismissal after that wait.
        if(db.queryForList(ITEMS+" and n.id=? and exists(select 1 from lily_preferences p where p.owner=n.owner and "+
            AlertRules.matches("p.alerts")+")",id,item.get("id")).isEmpty())continue;
        if(!send(id,chat,TelegramBot.buttons(chat,"📖 A new chapter is listed!\n"+item.get("title")+" · Ch. "+label,buttons))) return;
        sent++;
      }
      db.update("update telegram_links set delivered=greatest(delivered,?) where owner=? and chat_id=?",item.get("id"),id,chat);
      if(sent>=3) break;
    }
  }
  boolean send(long id,long chat,Map<String,Object> msg) {
    if(db.queryForObject("""
        select count(*) from telegram_links l join accounts a on a.id=l.owner
        where l.owner=? and l.chat_id=? and not l.paused and not a.banned
          and not exists(select 1 from lily_preferences p where p.owner=l.owner and p.blocked)
        """,Integer.class,id,chat)!=1) return false;
    boolean ok=gateway.send(msg);
    db.update("update telegram_links set delivery_error=? where owner=? and chat_id=?",!ok,id,chat);
    return ok;
  }
}
