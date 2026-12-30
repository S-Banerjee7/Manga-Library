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
                      boolean guide, boolean taste, boolean review) {
    void require(boolean feature) {
      if (!global || !enabled || !feature) throw new IllegalArgumentException("This assistance is switched off.");
    }
    public void reviewing() { require(review && personal); }
  }
  public State state(long id, boolean lock) {
    return db.queryForObject("""
        select c.enabled,coalesce(r.enabled,1),coalesce(r.personal,1),coalesce(r.external_ok,0),
               c.guide,c.taste,c.review_enabled
        from moriarty_control c left join moriarty_reader r on r.owner=? where c.id=1
        """+(lock?" for update":""),(r,i)->new State(r.getBoolean(1),r.getBoolean(2),r.getBoolean(3),
            r.getBoolean(4),r.getBoolean(5),r.getBoolean(6),r.getBoolean(7)),id);
  }
  record Preferences(boolean enabled,boolean personal,boolean external) {}
  @Transactional
  public void preferences(long id, Preferences p) {
    state(id,true);
    boolean consent=p.enabled && p.external;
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
    if(c.readerCap<0 || c.readerCap>100 || c.dailyCap<0 || c.dailyCap>100 || c.reviewReserve<0 || c.reviewReserve>c.dailyCap)
      throw new IllegalArgumentException("Choose 0 to 100 attempts.");
    if(db.update("""
        update moriarty_control set enabled=?,guide=?,taste=?,review_enabled=?,groq=?,openrouter=?,
        prefer_groq=?,reader_cap=?,daily_cap=?,review_reserve=?,revision=revision+1 where id=1 and revision=?
        """,c.enabled,c.guide,c.taste,c.review,c.groq,c.openrouter,c.preferGroq,
        c.readerCap,c.dailyCap,c.reviewReserve,c.revision)!=1)throw new IllegalStateException();
  }
  record Limit(long reader,Integer cap) {}
  void limit(Limit l) {
    if(l.cap!=null && (l.cap<0 || l.cap>100))throw new IllegalArgumentException("Choose 0 to 100 attempts.");
    db.update("""
        insert into moriarty_reader(owner,cap) select id,? from accounts where id=? and role<>'ADMIN'
        on duplicate key update cap=?
        """,l.cap,l.reader,l.cap);
  }
  @Transactional
  public void reset(long reader){
    state(reader,true);
    db.update("""
        insert into moriarty_reader(owner,reset_day,reset_at_count)
        select id,utc_date(),(select coalesce(sum(attempts),0) from moriarty_usage where day_utc=utc_date() and actor=?)
        from accounts where id=? and role<>'ADMIN'
        on duplicate key update reset_day=utc_date(),reset_at_count=(select coalesce(sum(attempts),0)
          from moriarty_usage where day_utc=utc_date() and actor=?)
        """,reader,reader,reader);
  }
  // One global row serializes daily reservations. Never hold a connection during inference.
  @Transactional
  public boolean reserve(long id, String provider, Prompts task) {
    State s=state(id,true);
    if(!s.global || !s.enabled || !s.external)return false;
    if(!switch(task){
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
      case "cloudflare" -> Boolean.parseBoolean(System.getenv("MORIARTY_CLOUDFLARE_ENABLED"));
      default -> false;
    })return false;
    int cap=db.queryForObject("""
        select if(a.role='ADMIN',101,coalesce(r.cap,?)+if(r.reset_day=utc_date(),r.reset_at_count,0)) from accounts a
        left join moriarty_reader r on r.owner=a.id where a.id=? and not a.banned
        """,Integer.class,c.readerCap,id);
    var day=db.queryForObject("select utc_date()",java.sql.Date.class);
    var allowed=db.queryForObject("""
        select coalesce(sum(attempts),0)<? and coalesce(sum(if(actor=?,attempts,0)),0)<?
          and (? or coalesce(sum(if(task not in ('REVIEW','MATCH','SOURCE','CATALOGUE'),attempts,0)),0)<?)
          and coalesce(sum(if(provider=?,attempts,0)),0)<20
        from moriarty_usage where day_utc=?
        """,Boolean.class,c.dailyCap,id,cap,task.investigation(),c.dailyCap-c.reviewReserve,provider,day);
    if(!Boolean.TRUE.equals(allowed))return false;
    db.update("delete from moriarty_usage where day_utc<date_sub(utc_date(),interval 6 day)");
    db.update("""
        insert into moriarty_usage(day_utc,provider,actor,task,attempts) values(?,?,?,?,1)
        on duplicate key update attempts=attempts+1
        """,day,provider,id,task.name());
    return true;
  }
}
