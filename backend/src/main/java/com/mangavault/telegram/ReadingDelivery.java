package com.mangavault.telegram;

import com.mangavault.auth.*;
import com.mangavault.metadata.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import static com.mangavault.telegram.DeliveryPolicy.*;
import static com.mangavault.telegram.LilyNews.num;

@Service
class ReadingDelivery {
  final JdbcTemplate db;
  final DeliveryPolicy policy;
  final Mail mail;
  final TelegramGateway gateway;
  final Releases releases;
  final TransactionTemplate tx;
  ReadingDelivery(JdbcTemplate db,DeliveryPolicy policy,Mail mail,TelegramGateway gateway,Releases releases,TransactionTemplate tx){
    this.db=db;this.policy=policy;this.mail=mail;this.gateway=gateway;this.releases=releases;this.tx=tx;
  }
  record Event(long owner,Long entry,Long release,Long notice,Kind kind,String label,String key){}
  record Destination(Channel channel,int slot,String address,String binding){}
  record Context(Map<String,Object> row,Map<String,String> links,String next,String latest,int unread){}
  static Long number(Map<String,Object> r,String key){return r.get(key)==null?null:num(r,key);}
  static String str(Map<String,Object> row,String key){return Objects.toString(row.get(key),"");}
  static String safe(String url){
    try{
      var uri=java.net.URI.create(url);
      if("https".equals(uri.getScheme())&&uri.getHost()!=null&&uri.getUserInfo()==null&&url.length()<1600)return url;
    }catch(RuntimeException ignored){}
    return null;
  }
  Context context(Event event){
    var rows=event.release!=null?db.queryForList(LilyNews.ITEMS.replace("and not n.dismissed","")+" and n.id=?",event.owner,event.release):
      db.queryForList("""
        select e.id entry_id,e.owner,e.chapter,e.title,e.status,e.favorite,e.local_bookmark bookmark,
          (t.entry_id is not null) tracked,coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id)) feed
        from entries e left join catalogue c on c.id=e.manga left join lily_tracking t on t.entry_id=e.id
        where e.owner=? and e.id=? and not e.alerts_excluded
        """,event.owner,event.entry);
    if(rows.isEmpty())return null;
    var row=rows.getFirst();
    if(Set.of("Completed","Dropped").contains(str(row,"status")))return null;
    String at=str(row,"chapter");
    String feed=str(row,"feed");
    if(event.release!=null&&(Releases.compare(event.label,at)<=0||db.queryForObject(
      "select count(*) from release_feeds where feed_key=? and problem is null",Integer.class,feed)!=1))return null;
    Map<String,String> links=new TreeMap<>(Releases::compare);
    if(!feed.isBlank()&&db.queryForObject("select count(*) from release_feeds where feed_key=? and problem is null",Integer.class,feed)>0){
      for(var r:releases.forDelivery(event.owner,number(row,"entry_id"),feed)){
        if(r.label()==null||!r.label().matches("[0-9]{1,18}(?:[.][0-9]{1,12})?[a-zA-Z]?")||safe(r.readerUrl())==null)continue;
        links.merge(r.label(),r.readerUrl(),(x,y)->x.equals(y)?x:"");
      }
    }
    var pending=links.keySet().stream().filter(x->Releases.compare(x,at)>0).toList();
    String next=pending.isEmpty()?null:links.get(pending.getFirst());
    // Never jump from a numbered position over a hole or ambiguous destination.
    if(next!=null&&(!at.isBlank()&&!at.matches("[0-9]{1,18}")||
      !pending.getFirst().equals(""+(at.isBlank()?1:Long.parseLong(at)+1))))next=null;
    String last=event.release!=null?event.label:links.isEmpty()?null:links.keySet().stream().toList().getLast();
    String latest=last==null?null:links.get(last);
    return new Context(row,links,safe(next),safe(latest),(int)pending.stream().filter(x->!links.get(x).isBlank()).count());
  }
  static final String ACCOUNT="""
    select a.email_chapters,a.chat_chapters,a.mail_topics,a.chat_topics,a.verified_email,
      coalesce(p.alerts,0) mask,coalesce(p.shared_lists,0) shared_lists,coalesce(p.blocked,0) blocked
    from accounts a left join lily_preferences p on p.owner=a.id where a.id=? and not a.banned
    """;
  List<Destination> destinations(Event event,Context ctx){
    if(ctx==null)return List.of();
    var users=db.queryForList(ACCOUNT,event.owner);
    if(users.isEmpty())return List.of();
    var a=users.getFirst();
    int mask=(int)num(a,"mask");
    boolean shared=AlertRules.eligible(mask,ctx.row);
    boolean pub=event.kind==Kind.Series;
    var routes=new ArrayList<Destination>();
    if(pub||shared||mask==0&&num(a,"shared_lists")==0&&event.entry!=null)
      routes.add(new Destination(Channel.Website,0,"",""));
    int emails=switch(str(a,"email_chapters")){
      case "favorites"->1;case "library"->8;case "tracked"->mask;default->0;
    };
    if(a.get("verified_email")!=null&&(pub?(num(a,"mail_topics")&8)!=0:AlertRules.eligible(emails,ctx.row))){
      String address=str(a,"verified_email");
      routes.add(new Destination(Channel.Email,0,address,TelegramGateway.digest(address)));
    }
    if(num(a,"blocked")==0&&(pub?(num(a,"chat_topics")&8)!=0:num(a,"chat_chapters")==1&&shared)){
      for(var link:db.queryForList("select slot,chat_id,connected from telegram_links where owner=? and chat_id is not null and not paused",event.owner)){
        String chat=str(link,"chat_id");
        routes.add(new Destination(Channel.Telegram,(int)num(link,"slot"),chat,TelegramGateway.digest(chat+":"+link.get("connected"))));
      }
    }
    return routes;
  }
  void release(long owner,long id){
    db.update("update lily_inbox set routed=true,web_visible=false where owner=? and id=?",owner,id);
    var r=db.queryForMap("select entry_id,feed,label,manga from lily_inbox where id=?",id);
    var event=new Event(owner,number(r,"entry_id"),id,null,Kind.Chapter,str(r,"label"),
      Objects.toString(r.get("entry_id"),"m"+r.get("manga"))+":"+r.get("feed")+":"+r.get("label"));
    var ctx=context(event);
    if(ctx==null)return;
    enqueue(event,ctx);
  }
  void enqueue(Event event,Context ctx){
    var zone=ReaderTime.zone(db,event.owner);
    var now=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
    for(var d:destinations(event,ctx)){
      var rules=policy.effective(event.owner,d.channel);
      Kind kind=event.kind;
      String key=event.key;
      String label=event.label;
      if(kind==Kind.Chapter&&rules.allows(Kind.Threshold)&&ctx.unread>=rules.threshold()){
        // One threshold notification for this saved position. Do not also send a chapter email.
        String thresholdKey=Objects.toString(event.entry,"m"+event.key.split(":")[0])+":"+str(ctx.row,"chapter")+":"+rules.threshold();
        if(db.queryForObject("select count(*) from reading_delivery where owner=? and channel=? and slot=? and kind='Threshold' and event_key=?",
           Integer.class,event.owner,d.channel.name(),d.slot,thresholdKey)==0){
          kind=Kind.Threshold;key=thresholdKey;
        }
      }
      if(!rules.allows(kind))continue;
      if(event.release!=null&&d.channel==Channel.Email&&
          db.queryForObject("select email_release_id from accounts where id=?",Long.class,event.owner)>=event.release)continue;
      var due=rules.due(now,now,zone);
      boolean immediate=d.channel==Channel.Website&&due.isPresent()&&!due.get().isAfter(now);
      String state=due.isEmpty()?"Excluded":immediate?"Published":"Queued";
      int priority=rules.system().prioritize()&&(kind==Kind.Series||kind==Kind.Season||kind==Kind.Threshold)?1:0;
      int changed=db.update("""
        insert into reading_delivery(owner,entry_id,release_id,notice_id,channel,slot,binding,kind,event_key,label,state,due,priority,reason)
        values(?,?,?,?,?,?,?,?,?,?,?,?,?,?) on duplicate key update duplicates=duplicates+1
        """,event.owner,event.entry,event.release,event.notice,d.channel.name(),d.slot,d.binding,kind.name(),key,label,state,
        LocalDateTime.ofInstant(due.orElse(now),ZoneOffset.UTC),priority,due.isEmpty()?"No common delivery window":null);
      if(changed==1&&immediate)publish(event,kind,ctx);
    }
  }
  String summary(Kind kind,Event e,Context ctx){
    return switch(kind){
      case Chapter->"Chapter "+e.label;
      case Threshold->ctx.unread+" unread chapters with links";
      case Milestone->"Chapter "+e.label+" reached";
      default->kind.title+(e.label.isBlank()?"":" · "+e.label);
    };
  }
  void publish(Event e,Kind kind,Context ctx){
    if(kind==Kind.Chapter)
      db.update("update lily_inbox set web_visible=true where id=? and owner=?",e.release,e.owner);
    else if(e.notice!=null)
      db.update("update notifications set web_visible=true where id=? and owner=?",e.notice,e.owner);
    else db.update("insert into notifications(owner,target,message,mail_ok,chat_ok) values(?,?,left(?,350),false,false)",
      e.owner,e.entry,LilyNews.safeText(ctx.row.get("title"))+" · "+summary(kind,e,ctx));
  }
  void capture(){
    for(var r:db.queryForList("""
      select id,owner,target from notifications n where reading_event and not web_visible and topic=8
      and not exists(select 1 from reading_delivery d where d.notice_id=n.id) order by id limit 50
      """)){
      Event e=new Event(num(r,"owner"),number(r,"target"),null,num(r,"id"),Kind.Series,"","series:"+r.get("id"));
      var ctx=context(e);
      if(ctx!=null)enqueue(e,ctx);
      db.update("update notifications set reading_event=false,mail_ok=false,chat_ok=false where id=?",e.notice);
    }
  }
  final AtomicBoolean busy=new AtomicBoolean();
  void sweep(){
    if(!busy.compareAndSet(false,true))return;
    Thread.startVirtualThread(()->{
      try{
        db.update("update reading_delivery set state='Uncertain',reason='Interrupted handoff',updated=utc_timestamp() where state='Sending' and updated<timestampadd(minute,-10,utc_timestamp())");
        db.update("delete from reading_delivery where created<timestampadd(day,-45,utc_timestamp()) limit 300");
        tx.executeWithoutResult(s->capture());
        extras();
        for(Channel c:Channel.values())try{drain(c);}catch(RuntimeException issue){warn(c.name());}
      }catch(RuntimeException failure){warn("collection");}
      finally{busy.set(false);}
    });
  }
  void warn(String part){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Reading delivery paused for {}",part);}
  // New progress is read from the same ledger as the reader's calendar. No guessed publication states.
  void extras(){
    for(long owner:db.queryForList("select id from accounts where not banned",Long.class)){
      boolean reminders=false,milestones=false;
      for(Channel channel:Channel.values()){
        var effective=policy.effective(owner,channel);
        reminders|=effective.allows(Kind.Reminder);
        milestones|=effective.allows(Kind.Milestone);
      }
      if(reminders){
        LocalDate day=LocalDate.now(ReaderTime.zone(db,owner));
        if(day.getDayOfWeek()==DayOfWeek.SUNDAY)
          for(long entry:db.queryForList("""
            select id from entries where owner=? and status='Reading' and not alerts_excluded
            and last_read<timestampadd(day,-7,utc_timestamp()) order by last_read desc,id limit 1
            """,Long.class,owner))extra(new Event(owner,entry,null,null,Kind.Reminder,"",day.toString()));
      }
      if(milestones)for(var row:db.queryForList("""
        select distinct e.id,e.chapter from entries e join history h on h.entry_id=e.id and h.current_label=e.chapter
        where e.owner=? and %s and h.source<>'reread' and h.happened>timestampadd(minute,-60,utc_timestamp())
        and e.chapter in ('10','25','50','100','200','500','1000') and not e.alerts_excluded limit 20
        """.formatted(com.mangavault.library.Reading.ACTIVE),owner))
        extra(new Event(owner,num(row,"id"),null,null,Kind.Milestone,str(row,"chapter"),row.get("id")+":"+row.get("chapter")));
    }
  }
  void extra(Event e){
    if(db.queryForObject("select count(*) from reading_delivery where owner=? and kind=? and event_key=?",Integer.class,
        e.owner,e.kind.name(),e.key)>0)return;
    tx.executeWithoutResult(s->{var ctx=context(e);if(ctx!=null)enqueue(e,ctx);});
  }
  record Job(long id,Event event,Destination dest,Context ctx,int attempts){}
  static Instant time(Map<String,Object> row,String name){return Instant.ofEpochSecond(num(row,name));}
  record Batch(Effective policy,List<Job> jobs){}
  Batch claim(Channel channel){
    var jobs=new ArrayList<Job>();
    Effective selected=null;
    Instant now=Instant.now();
    for(var row:db.queryForList("""
      select *,unix_timestamp(created) born,unix_timestamp(updated) touched from reading_delivery
      where channel=? and state in ('Queued','Retry') and due<=utc_timestamp()
      order by priority desc,due,id limit 30 for update skip locked
      """,channel.name())){
      long id=num(row,"id"),owner=num(row,"owner");
      if(!jobs.isEmpty()&&(owner!=jobs.getFirst().event.owner||num(row,"slot")!=jobs.getFirst().dest.slot))continue;
      var kind=Kind.valueOf(str(row,"kind"));
      var e=new Event(owner,number(row,"entry_id"),number(row,"release_id"),number(row,"notice_id"),kind,str(row,"label"),str(row,"event_key"));
      var ctx=context(e);
      var rule=policy.effective(owner,channel);
      var dest=destinations(e,ctx).stream().filter(d->d.channel==channel&&d.slot==num(row,"slot")&&d.binding.equals(row.get("binding"))).findFirst();
      boolean stopped=e.release!=null&&(
        channel==Channel.Email&&db.queryForObject("select email_release_id from accounts where id=?",Long.class,owner)>=e.release||
        channel==Channel.Telegram&&db.queryForObject("select count(*) from telegram_links where owner=? and slot=? and delivered>=?",Integer.class,owner,row.get("slot"),e.release)>0);
      if(stopped||dest.isEmpty()||!rule.allows(kind)||kind==Kind.Threshold&&ctx.unread<rule.threshold()
         ||kind==Kind.Milestone&&!e.label.equals(str(ctx.row,"chapter"))
         ||e.notice!=null&&db.queryForObject("select count(*) from notifications where id=? and owner=?",Integer.class,e.notice,owner)==0){
        exclude(id,"Preferences or title changed");continue;
      }
      var due=rule.due(time(row,"born"),now,ReaderTime.zone(db,owner));
      if(due.isEmpty()){exclude(id,"No common delivery window");continue;}
      if(due.get().isAfter(now)){
        db.update("update reading_delivery set due=from_unixtime(?) where id=?",due.get().getEpochSecond(),id);
        continue;
      }
      if(kind==Kind.Reminder&&db.queryForObject("select count(*) from entries where id=? and owner=? and status='Reading' and last_read<timestampadd(day,-7,utc_timestamp())",Integer.class,e.entry,owner)==0){
        exclude(id,"Reading resumed");continue;
      }
      if(channel==Channel.Website){
        publish(e,kind,ctx);
        db.update("update reading_delivery set state='Published',updated=utc_timestamp() where id=?",id);
        continue;
      }
      if(db.update("update reading_delivery set state='Sending',updated=utc_timestamp(),attempts=attempts+1 where id=? and state in ('Queued','Retry')",id)==1){
        selected=rule;
        jobs.add(new Job(id,e,dest.get(),ctx,(int)num(row,"attempts")+1));
        if(!rule.bundle()||jobs.size()>=Math.min(rule.system().groupSize(),channel==Channel.Telegram?4:12))break;
      }
    }
    return new Batch(selected,jobs);
  }
  void exclude(long id,String reason){
    db.update("update reading_delivery set state='Excluded',reason=?,updated=utc_timestamp() where id=?",reason,id);
  }
  void drain(Channel channel){
    for(int i=0;i<5;i++){
      var batch=tx.execute(s->claim(channel));
      if(batch==null||batch.jobs.isEmpty())break;
      Mail.Result result=Mail.Result.Uncertain;
      try{result=submit(channel,batch);}finally{finish(batch,result);}
    }
  }
  void finish(Batch batch,Mail.Result result){
    var config=batch.policy.system();
    for(var j:batch.jobs){
      String state=switch(result){
        case Accepted->"Accepted";case Uncertain->"Uncertain";case Rejected->"Failed";
        case Retry->j.attempts<config.attempts()?"Retry":"Failed";
      };
      String reason=switch(result){
        case Accepted->null;case Uncertain->"Handoff unknown. Check before sending anything else.";
        case Rejected->"Provider rejected request";case Retry->"Unavailable or rate limited";
      };
      db.update("""
        update reading_delivery set state=?,reason=?,updated=utc_timestamp(),
        due=if(?='Retry',timestampadd(minute,?,utc_timestamp()),due) where id=? and state='Sending'
        """,state,reason,state,config.retryMinutes(),j.id);
    }
  }
  Saved<ReadingLetter.Theme> theme(Kind kind){return policy.read("template:"+kind,ReadingLetter.defaults(kind),ReadingLetter.Theme.class);}
  Mail.Result submit(Channel channel,Batch batch){
    var first=batch.jobs.getFirst();
    var cards=new ArrayList<ReadingLetter.Card>();
    var actions=new ArrayList<List<Map<String,String>>>();
    var body=new StringBuilder(batch.policy.bundle()?"📚 Your reading digest":"📚 Lily’s updates");
    String origin=channel==Channel.Email?mail.site():gateway.site;
    for(Job j:batch.jobs){
      var e=j.event;
      String name=LilyNews.safeText(j.ctx.row.get("title"));
      String event=summary(e.kind,e,j.ctx);
      String chapter=str(j.ctx.row,"chapter");
      String progress=chapter.isBlank()?"":"Your chapter · "+chapter;
      String all=e.entry==null?null:origin+"/title/"+e.entry+"#chapters";
      cards.add(new ReadingLetter.Card(name,event,progress,j.ctx.next,j.ctx.latest,all));
      body.append("\n\n").append(name.substring(0,Math.min(name.length(),240))).append("\n").append(event);
      if(!progress.isEmpty())body.append("\n").append(progress);
      var links=new ArrayList<Map<String,String>>();
      String prefix=batch.jobs.size()>1?cards.size()+" · ":"";
      if(j.ctx.next!=null)links.add(Map.of("text",prefix+"Read next","url",j.ctx.next));
      if(j.ctx.latest!=null&&!j.ctx.latest.equals(j.ctx.next))links.add(Map.of("text",prefix+"Latest chapter","url",j.ctx.latest));
      if(safe(all)!=null)links.add(Map.of("text",prefix+"All chapters","url",all));
      if(!links.isEmpty())actions.add(links);
    }
    if(channel==Channel.Email){
      if(!mail.ready())return Mail.Result.Retry;
      var letter=ReadingLetter.render(origin,theme(batch.policy.bundle()?Kind.Digest:first.event.kind).value(),cards);
      return mail.reading(first.dest.address,letter.subject(),letter.plain(),letter.html());
    }
    actions.add(List.of(TelegramBot.tap("Manage alerts","/alerts")));
    var msg=TelegramBot.buttons(Long.parseLong(first.dest.address),body.toString(),actions);
    msg.remove("method");
    return gateway.reading(msg);
  }
}
