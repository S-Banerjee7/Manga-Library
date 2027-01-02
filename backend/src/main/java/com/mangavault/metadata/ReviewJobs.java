package com.mangavault.metadata;

import com.mangavault.auth.Owner;
import com.mangavault.metadata.MatchAssist.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

/** One bounded, reader-driven scan. Never store approvals, selections or apply requests. */
@RestController
@RequestMapping("/api/match-assist/job")
@RequiredArgsConstructor
public class ReviewJobs {
  final JdbcTemplate db;
  final Owner owner;
  final MatchAssist assist;
  final ObjectMapper json;
  public record ReviewJob(UUID run,int at,boolean whole,int total,int checked){}
  public record StartReview(UUID replace,int at,boolean whole){}
  public record ReviewStep(UUID run,int position,long id,long revision){}
  public record CancelReview(UUID run){}
  static IllegalArgumentException changed(){
    return new IllegalArgumentException("Saved review changed. Reload the list before continuing.");
  }
  @GetMapping
  public ReviewJob job(){
    return db.query("""
        select j.run_key,j.first_item,j.whole_list,count(*),count(s.evidence)
        from review_jobs j join review_steps s on j.run_key=s.run_key
        where j.owner=? and j.touched>utc_timestamp()-interval 7 day
        group by j.run_key,j.first_item,j.whole_list
        """,(rs,i)->new ReviewJob(UUID.fromString(rs.getString(1)),rs.getInt(2),rs.getBoolean(3),rs.getInt(4),rs.getInt(5)),
        owner.id()).stream().findFirst().orElse(new ReviewJob(null,0,false,0,0));
  }
  @PostMapping
  @Transactional
  public ReviewJob start(@RequestBody StartReview start){
    long actor=owner.id();
    db.queryForObject("select id from accounts where id=? for update",Long.class,actor);
    if(!Objects.equals(job().run,start.replace))throw changed();
    var queue=assist.queue();
    if(start.at<0||start.at>=queue.size()||start.whole&&start.at!=0)throw changed();
    var items=queue.subList(start.at,start.whole?queue.size():Math.min(queue.size(),start.at+12));
    if(items.size()>1000)throw new IllegalArgumentException("Choose a smaller batch for this library.");
    UUID run=UUID.randomUUID();
    db.update("delete from review_jobs where owner=?",actor);
    db.update("insert into review_jobs values(?,?,?,?,utc_timestamp())",actor,run.toString(),start.at,start.whole);
    var batch=new ArrayList<Object[]>();
    for(var item:items)batch.add(new Object[]{run.toString(),batch.size(),item.id(),item.revision()});
    db.batchUpdate("insert into review_steps values(?,?,?,?,null)",batch);
    return job();
  }
  @PostMapping("/discard")
  public void discard(@RequestBody CancelReview request){
    if(request.run==null||db.update("delete from review_jobs where owner=? and run_key=?",owner.id(),request.run.toString())!=1)throw changed();
  }
  @Scheduled(initialDelay=90000,fixedDelay=3600000)
  void expire(){
    db.update("delete from review_jobs where touched<=utc_timestamp()-interval 7 day limit 5");
  }
  @PostMapping("/step")
  public Preview step(@RequestBody ReviewStep step){
    if(step.run==null||step.position<0)throw changed();
    long actor=owner.id();
    String run=step.run.toString();
    var rows=db.query("""
        select e.title,e.edition,e.chapter,s.evidence from review_jobs j
        join review_steps s on j.run_key=s.run_key join entries e on e.owner=j.owner and e.id=s.entry_id
        where j.owner=? and j.run_key=? and s.ordinal_no=? and s.entry_id=? and s.entry_revision=?
          and e.revision=s.entry_revision and e.manga is null and e.sync_state='review'
          and j.touched>utc_timestamp()-interval 7 day
        """,(rs,i)->new Saved(new Item(step.id,step.revision,rs.getString(1),rs.getString(2),rs.getString(3)),rs.getString(4)),
        actor,run,step.position,step.id,step.revision);
    if(rows.isEmpty())throw changed();
    var saved=rows.getFirst();
    if(saved.evidence!=null)return assist.show(saved.item,json.readValue(saved.evidence,Evidence.class));
    var result=assist.research(saved.item);
    String snapshot=json.writeValueAsString(result);
    if(snapshot.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>32768)
      throw new IllegalArgumentException("Large result. Review this title separately.");
    var preview=assist.show(saved.item,result);
    if(db.update("""
        update review_steps s join review_jobs j on j.run_key=s.run_key set s.evidence=?,j.touched=utc_timestamp()
        where j.owner=? and s.run_key=? and s.ordinal_no=? and s.evidence is null
        """,snapshot,actor,run,step.position)<1)throw changed();
    return preview;
  }
  record Saved(Item item,String evidence){}
}
