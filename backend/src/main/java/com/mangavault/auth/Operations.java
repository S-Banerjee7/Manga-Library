package com.mangavault.auth;

import java.util.*;
import java.util.concurrent.atomic.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;

@org.springframework.stereotype.Component
class Traffic extends org.springframework.web.filter.OncePerRequestFilter {
  final LongAdder requests=new LongAdder(), errors=new LongAdder(), elapsed=new LongAdder();
  protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
      throws java.io.IOException, ServletException {
    if(!req.getRequestURI().startsWith("/api/")){chain.doFilter(req,res);return;}
    long start=System.nanoTime();
    boolean done=false;
    try{chain.doFilter(req,res);done=true;}
    finally{
      elapsed.add(System.nanoTime()-start);
      requests.increment();
      if(!done||res.getStatus()>=500)errors.increment();
    }
  }
}

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class Operations {
  final JdbcTemplate db;
  final Owner owner;
  final Moderation moderation;
  final Traffic traffic;
  final Access access;
  @GetMapping("/admin/operations")
  Object metrics(){
    var rt=Runtime.getRuntime();
    long count=traffic.requests.sum();
    return Map.of("people",db.queryForList("select id,username,role,tier,permissions,last_login from accounts order by username"),
      "requests",count,"errors",traffic.errors.sum(),"meanMs",traffic.elapsed.sum()/1000000/Math.max(count,1),
      "mailFailures",access.mailErrors(),"heap",(rt.totalMemory()-rt.freeMemory())/1_000_000,"maxHeap",rt.maxMemory()/1_000_000,
      "jobs",db.queryForObject("select count(*) from jobs",Long.class),
      "batches",db.queryForList("select state,count(*) total,coalesce(sum(failed),0) failures from jobs group by state"),
      "events",db.queryForList("select actor_id,action,flag_id,created from staff_events order by id desc limit 30"));
  }
  record Grant(String role,int permissions,String tier){}
  @PostMapping("/admin/grant/{id}")
  @Transactional
  void grant(@PathVariable long id,@RequestBody Grant g){
    if(!Set.of("READER","MODERATOR").contains(g.role)||!Set.of("FREE","PREMIUM").contains(g.tier)
        ||g.permissions<0||g.permissions>7)throw new IllegalArgumentException("Invalid permission.");
    String name=db.queryForObject("select username from accounts where id=? and role<>'ADMIN' and banned=false for update",String.class,id);
    int bits=g.role.equals("READER")?0:g.permissions|1;
    db.update("update accounts set role=?,permissions=?,tier=?,session_version=session_version+1 where id=?",g.role,bits,g.tier,id);
    db.update("delete from telegram_links where owner=?",id);
    moderation.log(id,"permissions",name+" "+g.role+" "+bits+" "+g.tier);
    db.update("insert into notifications(owner,message) values(?,?)",id,"Your permissions were updated. Reconnect Lily in Settings.");
  }
  @PostMapping("/flags/{id}")
  @Transactional
  void flag(@PathVariable long id){
    long me=owner.id();
    if(db.update("""
        insert ignore into flags(reporter,message_id)
          select ?,c.id from comments c join accounts a on c.author=a.id
          where c.id=? and c.author<>? and a.role='READER' and not c.removed
        """,me,id,me)>0)
      db.update("insert into notifications(owner,message) select id,'A comment needs review.' from accounts where role='ADMIN'");
  }
  int permitted(int bit){
    var rows=db.queryForList("""
        select case when role='ADMIN' then 7 else permissions end as rights_mask from accounts
        where id=? and role in ('ADMIN','MODERATOR') and banned=false for update
        """,Integer.class,owner.id());
    if(rows.isEmpty()||(rows.getFirst()&bit)==0)throw new AccessDeniedException("Access restricted");
    return rows.getFirst();
  }
  @GetMapping("/staff")
  @Transactional
  Object queue(){
    int bits=permitted(1);
    return Map.of("bits",bits,"rows",db.queryForList("""
      select f.id,c.body,a.username,f.created from flags f join comments c on c.id=f.message_id
      join accounts a on c.author=a.id where a.role='READER' and not c.removed and not f.resolved
      order by f.id limit 50
      """));
  }
  @PostMapping("/staff/{id}/{action}")
  @Transactional
  void review(@PathVariable long id,@PathVariable String action){
    permitted(switch(action){
      case "resolve"->1; case "remove"->2; case "mute"->4;
      default->throw new IllegalArgumentException("Unknown operation.");
    });
    var row=db.queryForMap("""
        select c.id,c.author from flags f join comments c on c.id=f.message_id
        join accounts a on c.author=a.id where f.id=? and not f.resolved and not c.removed and a.role='READER' for update
        """,id);
    if(action.equals("mute"))db.update("update accounts set muted=true where id=?",row.get("author"));
    if(action.equals("remove"))db.update("update comments set removed=true,body='',spoiler=false where id=?",row.get("id"));
    db.update("update flags set resolved=true where message_id=?",row.get("id"));
    db.update("insert into staff_events(actor_id,action,flag_id) values(?,?,?)",owner.id(),action,id);
  }
}
