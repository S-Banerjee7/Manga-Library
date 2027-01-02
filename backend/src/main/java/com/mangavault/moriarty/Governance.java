package com.mangavault.moriarty;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class Governance {
  final JdbcTemplate db;
  public record State(boolean global, boolean enabled, boolean personal, boolean external,
                      boolean guide, boolean taste, boolean review, int minutes, int exchanges) {
    void require(boolean feature) {
      if (!global || !enabled || !feature) throw new IllegalArgumentException("This assistance is switched off.");
    }
    public void reviewing() { require(review && personal); }
  }
  public State state(long id, boolean lock) {
    return state(id,lock,false);
  }
  public State state(long id,boolean lock,boolean telegram){
    return db.queryForObject("""
        select c.enabled,coalesce(r.enabled,1),coalesce(r.personal,1),(c.enabled and coalesce(r.enabled,1) and coalesce(r.external_ok,if(r.owner is null and exists(select 1 from model_routes where enabled and reviewed is not null and not retired),1,0))),
               if(?,c.lily,c.website and c.guide),c.website and c.taste,c.website and c.review_enabled,c.memory_minutes,c.exchanges
        from moriarty_control c left join moriarty_reader r on r.owner=? where c.id=1
        """+(lock?" for update":""),(r,i)->new State(r.getBoolean(1),r.getBoolean(2),r.getBoolean(3),
            r.getBoolean(4),r.getBoolean(5),r.getBoolean(6),r.getBoolean(7),r.getInt(8),r.getInt(9)),telegram,id);
  }
  record Preferences(boolean enabled,boolean personal,boolean external) {}
  @Transactional
  public void preferences(long id, Preferences p) {
    state(id,true);
    Boolean prior=db.queryForObject("select max(external_ok) from moriarty_reader where owner=?",Boolean.class,id);
    boolean consent=prior!=null&&(!p.enabled||Boolean.FALSE.equals(db.queryForObject(
      "select enabled from moriarty_reader where owner=?",Boolean.class,id)))?prior:p.external;
    db.update("""
        insert into moriarty_reader(owner,enabled,personal,external_ok) values(?,?,?,?)
        on duplicate key update enabled=?,personal=?,external_ok=?
        """,id,p.enabled,p.personal,consent,p.enabled,p.personal,consent);
  }
  record Controls(boolean enabled,boolean guide,boolean taste,boolean review,boolean groq,
                  boolean openrouter,boolean preferGroq,int readerCap,int dailyCap,int reviewReserve,long revision) {}
  Controls controls() {
    return db.queryForObject("select * from moriarty_control where id=1",(r,i)->new Controls(
        r.getBoolean("enabled"),r.getBoolean("guide"),r.getBoolean("taste"),r.getBoolean("review_enabled"),
        r.getBoolean("groq"),r.getBoolean("openrouter"),r.getBoolean("prefer_groq"),
        r.getInt("reader_cap"),r.getInt("daily_cap"),r.getInt("review_reserve"),r.getLong("revision")));
  }
  void configure(Controls c) {
    if(c.readerCap<0 || c.readerCap>1000000 || c.dailyCap<0 || c.dailyCap>1000000 || c.reviewReserve<0 || c.reviewReserve>c.dailyCap)
      throw new IllegalArgumentException("Choose 0 to 1000000.");
    if(db.update("""
        update moriarty_control set enabled=?,guide=?,taste=?,review_enabled=?,groq=?,openrouter=?,
        prefer_groq=?,reader_cap=?,daily_cap=?,review_reserve=?,revision=revision+1 where id=1 and revision=?
        """,c.enabled,c.guide,c.taste,c.review,c.groq,c.openrouter,c.preferGroq,
        c.readerCap,c.dailyCap,c.reviewReserve,c.revision)!=1)throw new IllegalStateException();
  }
  public record Options(boolean website,boolean lily,boolean professor,int minutes,int exchanges,String intelligence,String quota,long revision){}
  public Options options(){
    return db.queryForObject("select * from moriarty_control where id=1",(r,i)->new Options(r.getBoolean("website"),r.getBoolean("lily"),r.getBoolean("professor"),r.getInt("memory_minutes"),r.getInt("exchanges"),r.getString("intelligence"),r.getString("quota_mode"),r.getLong("revision")));
  }
  void configure(Options o){
    if(o.minutes<5||o.minutes>720||o.exchanges<1||o.exchanges>40||!Set.of("Maximum","Balanced","Economy").contains(o.intelligence)
        ||!Set.of("Dynamic","Hybrid","Static").contains(o.quota))throw new IllegalArgumentException("Check mode and context limits.");
    if(db.update("update moriarty_control set website=?,lily=?,professor=?,memory_minutes=?,exchanges=?,intelligence=?,quota_mode=?,revision=revision+1 where id=1 and revision=?",
        o.website,o.lily,o.professor,o.minutes,o.exchanges,o.intelligence,o.quota,o.revision)!=1)throw new IllegalStateException();
  }
  boolean passed(String provider,String model,String capability){
    return db.queryForObject("select count(*) from route_checks where provider=? and model=? and capability=? and result='Passed'",Integer.class,provider,model,capability)==1;
  }
  List<Registry.Route> routes(){
    return db.query("select * from model_routes order by provider,priority desc,model",(r,i)->new Registry.Route(
        r.getString("provider"),r.getString("model"),r.getString("specialty"),r.getInt("priority"),r.getBoolean("enabled"),
        r.getBoolean("retired"),r.getTimestamp("reviewed")!=null,r.getInt("ceiling"),r.getLong("revision"),r.getBoolean("free_account")));
  }
  @Transactional
  public long begin(long id,String provider,Prompts task,String model,String channel){
    if(!reserve(id,provider,task,model,channel.equals("Telegram"),channel.equals("Test")))return 0;
    db.update("delete from model_calls where opened<date_sub(utc_date(),interval 7 day) limit 50");
    db.update("update model_calls set outcome='Interrupted' where outcome='Running' and opened<timestampadd(minute,-4,now())");
    db.update("insert into model_calls(actor,provider,model,task,channel) values(?,?,?,?,?)",id,provider,model,task.name(),channel);
    return db.queryForObject("select last_insert_id()",Long.class);
  }
  void finish(long call,String outcome,long elapsed,int[] tokens){
    db.update("update model_calls set outcome=?,elapsed_ms=?,input_tokens=?,output_tokens=? where id=?",
        outcome,elapsed,tokens==null?null:tokens[0],tokens==null?null:tokens[1],call);
  }
  record Limit(long reader,Integer cap) {}
  void limit(Limit l) {
    if(l.cap!=null && (l.cap<0 || l.cap>1000000))throw new IllegalArgumentException("Choose 0 to 1000000.");
    db.update("""
        insert into moriarty_reader(owner,cap) select id,? from accounts where id=? and role<>'ADMIN'
        on duplicate key update cap=?
        """,l.cap,l.reader,l.cap);
  }
  @Transactional
  public void reset(long reader){
    state(reader,true);
    int spent=db.queryForObject("""
        select greatest(0,coalesce(sum(attempts),0)-
          (select count(*) from model_calls where actor=? and opened>=utc_date() and outcome not in ('Success','Running')))
        from moriarty_usage where day_utc=utc_date() and actor=?
        """,Integer.class,reader,reader);
    db.update("""
        insert into moriarty_reader(owner,reset_day,reset_at_count)
        select id,utc_date(),? from accounts where id=? and role<>'ADMIN'
        on duplicate key update reset_day=utc_date(),reset_at_count=?
        """,spent,reader,spent);
  }
  // One global row serializes daily reservations. Never hold a connection during inference.
  @Transactional
  public boolean reserve(long id, String provider, Prompts task) {
    return reserve(id,provider,task,null,false);
  }
  @Transactional
  public boolean reserve(long id,String provider,Prompts task,String model,boolean telegram) {
    return reserve(id,provider,task,model,telegram,false);
  }
  private boolean reserve(long id,String provider,Prompts task,String model,boolean telegram,boolean probe){
    State s=state(id,true,telegram);
    if(!s.global)return false;
    if(probe){
      if(model==null||db.queryForObject("select count(*) from accounts where id=? and role='ADMIN' and not banned",Integer.class,id)!=1)return false;
    }else if(!s.enabled||!s.external)return false;
    if(model!=null && db.queryForObject("""
        select count(*) from model_routes r where provider=? and model=? and (enabled or ?) and free_account and not retired and reviewed is not null
        and (ceiling=0 or ceiling>(select count(*) from model_calls c where c.provider=r.provider and c.model=r.model and opened>=utc_date()))
        """,Integer.class,provider,model,probe)!=1)return false;
    if(!probe&&!switch(task){
      case REVIEW,MATCH -> s.review && s.personal;
      case CATALOGUE,SOURCE -> s.review;
      case TASTE -> s.taste && s.personal;
      case PICKS,PERSONAL -> s.guide && s.personal;
      default -> s.guide;
    })return false;
    var c=controls();
    if(!switch(provider){
      case "groq" -> c.groq;
      case "openrouter" -> c.openrouter;
      case "cloudflare" -> true;
      default -> false;
    })return false;
    int cap=db.queryForObject("""
        select if(a.role='ADMIN',2147483647,coalesce(r.cap,?)+if(r.reset_day=utc_date(),r.reset_at_count,0)) from accounts a
        left join moriarty_reader r on r.owner=a.id where a.id=? and not a.banned
        """,Integer.class,c.readerCap,id);
    var day=db.queryForObject("select utc_date()",java.sql.Date.class);
    var allowed=db.queryForObject("""
        select coalesce(sum(attempts),0)<? and (coalesce(sum(if(actor=?,attempts,0)),0)-
          (select count(*) from model_calls where actor=? and opened>=utc_date() and outcome not in ('Success','Running')))<?
          and (? or coalesce(sum(if(task not in ('REVIEW','MATCH','SOURCE','CATALOGUE'),attempts,0)),0)<?)

        from moriarty_usage where day_utc=?
        """,Boolean.class,c.dailyCap,id,id,cap,task.investigation(),c.dailyCap-c.reviewReserve,day);
    if(!Boolean.TRUE.equals(allowed))return false;
    db.update("delete from moriarty_usage where day_utc<date_sub(utc_date(),interval 6 day)");
    db.update("""
        insert into moriarty_usage(day_utc,provider,actor,task,attempts) values(?,?,?,?,1)
        on duplicate key update attempts=attempts+1
        """,day,provider,id,task.name());
    return true;
  }
}
