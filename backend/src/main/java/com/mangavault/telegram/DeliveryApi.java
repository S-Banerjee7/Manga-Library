package com.mangavault.telegram;

import com.mangavault.auth.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.mangavault.telegram.DeliveryPolicy.*;

@RestController
class DeliveryApi {
  final Owner owner;
  final DeliveryPolicy policy;
  final ReadingDelivery service;
  final JdbcTemplate db;
  DeliveryApi(Owner owner,DeliveryPolicy policy,ReadingDelivery service,JdbcTemplate db){
    this.owner=owner;this.policy=policy;this.service=service;this.db=db;
  }
  long admin(){
    long id=owner.id();
    if(db.queryForObject("select count(*) from accounts where id=? and role='ADMIN' and not banned",Integer.class,id)!=1)
      throw new org.springframework.security.access.AccessDeniedException("Administrator required");
    return id;
  }
  record Preference(Channel channel,long revision,Rules rules){}
  @GetMapping("/api/account/reading-delivery")
  Object preferences(){
    long id=owner.id();
    var list=new ArrayList<Object>();
    for(Channel c:Channel.values()){
      var current=policy.effective(id,c);
      var saved=policy.rules("reader:"+c+":"+id,current.choice());
      list.add(Map.of("channel",c,"saved",saved,"enabled",ALL.stream().filter(current::allows).toList(),
        "scheduled",current.bundle(),"threshold",current.threshold()));
    }
    return Map.of("list",list,"zone",ReaderTime.zone(db,id).getId());
  }
  @Transactional
  @PostMapping("/api/account/reading-delivery")
  void change(@RequestBody Preference p){
    require(p.rules,p.channel);long id=owner.id();
    AlertRules.lock(db,id);
    policy.write("reader:"+p.channel+":"+id,p.revision,p.rules,id);
    reconcile(id,p.channel);
  }
  void require(Rules rules,Channel channel){
    if(channel==null||rules==null||rules.frequency()==null||rules.time()==null||rules.quietFrom()==null||rules.quietTo()==null)throw invalid();
    rules.validate();
  }
  void reconcile(long id,Channel c){
    // Pending sends are evaluated again, including a change from scheduled to instant.
    var rule=policy.effective(id,c);
    for(Kind k:ALL)if(!rule.allows(k))db.update("""
      update reading_delivery set state='Excluded',reason='Preference changed',updated=utc_timestamp()
      where owner=? and channel=? and kind=? and state in ('Queued','Retry')
      """,id,c.name(),k.name());
    db.update("update reading_delivery set due=utc_timestamp() where owner=? and channel=? and state='Queued'",id,c.name());
  }
  @GetMapping("/api/admin/reading-delivery")
  Object settings(@RequestParam(defaultValue="Email") Channel channel,@RequestParam(defaultValue="0") long reader,
                  @RequestParam(defaultValue="Chapter") Kind kind){
    admin();
    var readers=db.queryForList("""
      select a.id,a.username,a.email_chapters,a.chat_chapters+0 chat,a.verified_email is not null linked,
       coalesce(p.alerts,0) mask,coalesce(p.blocked,0) blocked,a.mail_topics,a.chat_topics,
       (select count(*) from telegram_links t where t.owner=a.id and not t.paused and t.chat_id is not null) chats
      from accounts a left join lily_preferences p on p.owner=a.id where not a.banned order by a.id
      """);
    var result=new LinkedHashMap<String,Object>();
    result.put("global",policy.global());
    result.put("channel",policy.rules("channel:"+channel,OPEN));
    result.put("defaults",policy.rules("default:"+channel,DEFAULT));
    result.put("template",service.theme(kind));
    result.put("original",ReadingLetter.defaults(kind));
    result.put("readers",readers);
    if(reader!=0){
      var rule=policy.effective(reader,channel);
      result.put("cap",policy.rules("cap:"+channel+":"+reader,OPEN));
      result.put("choice",rule.choice());
      result.put("enabled",ALL.stream().filter(rule::allows).toList());
      result.put("zone",ReaderTime.zone(db,reader).getId());
    }
    return result;
  }
  record DeliveryUpdate(String scope,Channel channel,long reader,long revision,Rules rules,SystemRules global,
                Kind kind,ReadingLetter.Theme template,boolean confirmed){}
  @PostMapping("/api/admin/reading-delivery")
  @Transactional
  void save(@RequestBody DeliveryUpdate input){
    admin();
    if(!input.confirmed||input.scope==null)throw invalid();
    switch(input.scope){
      case "system"->{
        if(input.global==null)throw invalid();
        input.global.validate();policy.write("system",input.revision,input.global,null);
      }
      case "channel","default","cap"->{
        require(input.rules,input.channel);
        Long reader=null;
        if(input.scope.equals("cap")){
          reader=input.reader;
          if(db.queryForObject("select count(*) from accounts where id=? and not banned",Integer.class,reader)!=1)throw invalid();
        }
        policy.write(input.scope+":"+input.channel+(reader==null?"":":"+reader),input.revision,input.rules,reader);
      }
      case "template"->{
        if(input.kind==null||input.template==null)throw invalid();
        input.template.validate();
        policy.write("template:"+input.kind,input.revision,input.template,null);
        return;
      }
      default->throw invalid();
    }
    for(long reader:db.queryForList("select id from accounts where not banned",Long.class))
      for(Channel c:Channel.values())reconcile(reader,c);
  }
  record Sample(Kind kind,ReadingLetter.Theme template,boolean send,boolean confirmed){}
  private Instant lastTest=Instant.EPOCH;
  @PostMapping("/api/admin/reading-delivery/sample")
  Object sample(@RequestBody Sample input){
    long id=admin();
    if(input.kind==null||input.template==null)throw invalid();
    String origin=service.mail.ready()?service.mail.site():"https://example.org";
    var rows=new ArrayList<ReadingLetter.Card>();
    rows.add(new ReadingLetter.Card("Aster Tide",input.kind==Kind.Digest?"Chapter 18":input.kind.title,
      "Your chapter · 12",origin+"/library",origin+"/library",origin+"/library"));
    if(input.kind==Kind.Digest)rows.add(new ReadingLetter.Card("Glass Orchard","Season complete","Your chapter · 36",null,null,origin+"/library"));
    var sample=ReadingLetter.render(origin,input.template,rows);
    if(!input.send)return Map.of("html",sample.html());
    String email=db.queryForObject("select verified_email from accounts where id=? and role='ADMIN' and not banned",String.class,id);
    if(!input.confirmed||email==null||!service.mail.ready())throw new IllegalArgumentException("Verify your Gmail and check configuration first.");
    synchronized(this){
      if(lastTest.plusSeconds(60).isAfter(Instant.now()))throw new IllegalArgumentException("Wait one minute between test messages.");
      lastTest=Instant.now();
    }
    return Map.of("status",service.mail.reading(email,"[Test] "+sample.subject(),sample.plain(),sample.html()));
  }
  @GetMapping("/api/admin/reading-delivery/log")
  Object log(@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="0") long reader,
             @RequestParam(required=false) Channel channel,@RequestParam(required=false) Kind kind,
             @RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate until,
             @RequestParam(defaultValue="0") long before){
    admin();
    if(search.length()>64||before<0||reader<0||from!=null&&until!=null&&until.isBefore(from))throw invalid();
    String where=" from reading_delivery d join accounts a on a.id=d.owner where 1=1";
    List<Object> args=new ArrayList<>();
    if(channel!=null){where+=" and channel=?";args.add(channel.name());}
    if(kind!=null){where+=" and kind=?";args.add(kind.name());}
    if(reader>0){where+=" and d.owner=?";args.add(reader);}
    if(from!=null){where+=" and d.created>=?";args.add(from);}
    if(until!=null){where+=" and d.created<?";args.add(until.plusDays(1));}
    if(!search.isBlank()){
      where+=" and locate(lower(?),lower(concat_ws(' ',d.id,a.username,d.kind,d.channel,d.state,d.reason)))>0";
      args.add(search.strip());
    }
    var stats=db.queryForList("select d.state,count(*) total,sum(d.attempts) attempts,sum(greatest(d.attempts-1,0)) retries,sum(d.duplicates) duplicates"+where+" group by d.state",args.toArray());
    if(before>0){where+=" and d.id<?";args.add(before);}
    var items=db.queryForList("select d.id,a.username,d.channel,d.kind,d.state,d.reason,d.attempts,d.duplicates,d.created,d.updated,d.due"+where+" order by d.id desc limit 40",args.toArray());
    return Map.of("stats",stats,"items",items);
  }
  record Action(long id,String action,boolean confirmed){}
  @PostMapping("/api/admin/reading-delivery/queue")
  @Transactional
  void action(@RequestBody Action a){
    admin();
    if(!a.confirmed||a.action==null)throw invalid();
    int n=switch(a.action){
      case "retry"->db.update("update reading_delivery set state='Queued',reason='Manual retry',due=utc_timestamp(),updated=utc_timestamp() where id=? and state='Failed' and updated<=timestampadd(minute,-1,utc_timestamp())",a.id);
      case "cancel"->db.update("update reading_delivery set state='Cancelled',reason='Admin cancelled',updated=utc_timestamp() where id=? and state in ('Queued','Retry')",a.id);
      default->throw invalid();
    };
    if(n!=1)throw new IllegalArgumentException("Refresh the queue. Retry only a confirmed failure after one minute.");
  }
  record Announcement(long edition,Kind kind,String label,boolean confirmed){}
  @GetMapping("/api/admin/reading-delivery/editions")
  Object editions(@RequestParam String query){
    admin();
    if(query.strip().length()<2||query.length()>100)throw invalid();
    return db.queryForList("select id,title,format from catalogue where locate(?,title)>0 order by title limit 12",query.strip());
  }
  @PostMapping("/api/admin/reading-delivery/announce")
  @Transactional
  Object announce(@RequestBody Announcement a){
    admin();
    if(!a.confirmed||!Set.of(Kind.Season,Kind.Translation,Kind.Alternate).contains(a.kind)||
       a.label==null||!a.label.matches("[0-9]{1,12}([.][0-9]{1,8})?[a-zA-Z]?"))throw invalid();
    int queued=0;
    for(var row:db.queryForList("select owner,id from entries where manga=? and not alerts_excluded and status not in ('Completed','Dropped') for update",a.edition)){
      long id=LilyNews.num(row,"id");
      var event=new ReadingDelivery.Event(LilyNews.num(row,"owner"),id,null,null,a.kind,a.label,id+":"+a.edition+":"+a.label);
      var ctx=service.context(event);
      if(ctx==null||ReadingDelivery.safe(ctx.links().get(a.label))==null)continue;
      int hours=policy.global().value().cooldownHours();
      if(hours>0&&db.queryForObject("select count(*) from reading_delivery where entry_id=? and kind=? and event_key<>? and created>timestampadd(hour,?,utc_timestamp())",
        Integer.class,id,a.kind.name(),event.key(),-hours)>0)continue;
      service.enqueue(event,ctx);queued++;
    }
    return Map.of("eligibleEditions",queued);
  }
}
