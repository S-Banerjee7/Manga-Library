package com.mangavault.metadata;

import static com.mangavault.metadata.SourceMapping.check;
import com.mangavault.auth.Owner;
import com.mangavault.common.WorkWindow;
import com.mangavault.metadata.ReleaseClient.Release;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/admin/sources")
@RequiredArgsConstructor
class SourceManager {
  final JdbcTemplate db;
  final Owner owner;
  final Releases releases;
  final ObjectMapper json;
  final MetadataProvider provider;
  final WorkWindow window;
  final TransactionTemplate tx;

  record SourceAction(String action,String key,long revision,long version,SourceMapping config,String data,boolean reviewed) {}

  @GetMapping
  Object registry(@RequestParam(defaultValue="0") long before) {
    return db.queryForList("""
      select v.id,r.source_key,r.state,r.revision,r.live_id,r.checked,r.problem,r.due,
        v.config_json,v.created,v.tested,c.title,c.format,
        (select count(*) from entries e where e.manga=c.id and e.feed_override is null) affected
      from source_versions v join source_registry r using(source_key)
      left join catalogue c on c.edition_uid=r.edition_uid
      where (?=0 or v.id<?) order by v.id desc limit 25
      """,before,before);
  }

  record SourcePreview(List<Release> items,String synopsis) {
    SourcePreview preview(){return new SourcePreview(items.stream().limit(10).toList(),synopsis);}
  }

  private SourcePreview fetch(SourceMapping m) {
    m.validate();
    if(m.manual())return new SourcePreview(m.parse(json,""),"");
    check(provider.enabled() && !m.permission().isBlank(),"Enable permitted metadata access and record the permission first.");
    var rows=new ArrayList<Release>();
    String summary="";
    try {
      for(int page=1;page<=m.pages();page++){
        var url=SourceTransport.address(m.expand(m.endpoint(),page,""));
        String data=SourceTransport.get(m.key(),url,m.bearer());
        int n=rows.size();
        rows.addAll(m.parse(json,data));
        if(page==1)summary=m.summary(json,data);
        rows=new ArrayList<>(Releases.sorted(rows));
        check(rows.size()>n,"Repeated page.");
      }
      check(Releases.highest(rows)!=null,"Missing numbered releases.");
      return new SourcePreview(rows,summary);
    } catch(Exception invalid){
      throw new IllegalArgumentException("Source test failed. Check the approved origin, access, mapping and page limits.");
    }
  }

  private SourceMapping mapping(String key,long version){
    return json.readValue(db.queryForObject("select config_json from source_versions where id=? and source_key=?",
        String.class,version,key),SourceMapping.class);
  }

  @PostMapping
  synchronized Object manageSource(@RequestBody SourceAction request){
    String action=request.action;
    check(Set.of("preview","draft","test","activate","disable","archive").contains(action),"Unknown source operation.");
    boolean draft=action.equals("draft");
    var m=draft || action.equals("preview")?request.config:mapping(request.key,request.version);
    check(m!=null && Objects.equals(m.key(),request.key),"Select the matching source.");
    m.validate();
    if(action.equals("preview")) return new SourcePreview(m.parse(json,request.data),m.summary(json,request.data)).preview();
    long actor=owner.id();
    boolean test=action.equals("test"),activate=action.equals("activate");
    if(test || activate)check(request.reviewed && (m.manual() || !m.permission().isBlank()),
        "Review permission, format, language and edition before continuing.");
    if(test)check(!db.queryForList("""
        select source_key from source_registry where source_key=? and revision=?
        """,request.key,request.revision).isEmpty(),"Reload this source.");
    var items=test?fetch(m):new SourcePreview(List.of(),"");
    tx.executeWithoutResult(s->{
      if(draft && request.revision==0)
        db.update("insert into source_registry(source_key,edition_uid) values(?,?)",m.key(),m.edition());
      var state=db.queryForMap("select * from source_registry where source_key=? for update",m.key());
      check(m.edition().equals(state.get("edition_uid")) && ((Number)state.get("revision")).longValue()==request.revision,
          "This source changed or belongs to another edition. Reload the registry.");
      if(draft || activate || test)check(!db.queryForList(
          "select id from catalogue where edition_uid=? and format=? for update",m.edition(),m.format()).isEmpty(),
          "Check the edition and format. Automatic title matching is disabled.");
      if(draft) {
        db.update("insert into source_versions(source_key,config_json) values(?,?)",m.key(),json.writeValueAsString(m));
      } else if(test){
        db.update("update source_versions set sample=?,tested=now() where source_key=? and id=?",
            json.writeValueAsString(items),m.key(),request.version);
      } else if(activate) {
        String sample=db.queryForObject("""
            select case when tested>=timestampadd(hour,-1,now()) then sample end
            from source_versions where id=? and source_key=?
            """,String.class,request.version,m.key());
        check(sample!=null,"Test this revision again before activation.");
        var verified=json.readValue(sample,SourcePreview.class);
        if(!m.manual()) releases.store("registry:"+request.version,verified.items,null);
        db.update("""
            update source_registry set state='active',live_id=?,priority=?,problem=null,checked=now(),
            link_url=?,synopsis=nullif(?,''),due=if(?,null,timestampadd(hour,?,now())) where source_key=?
            """,request.version,m.priority(),m.manual()?m.expand(m.endpoint(),1,""):null,verified.synopsis,m.manual(),m.hours(),m.key());
        selectEdition(m.edition());
      } else {
        db.update("update source_registry set state=?,live_id=null,due=null where source_key=?",
            action.equals("archive")?"archived":"disabled",m.key());
        selectEdition(m.edition());
      }
      db.update("update source_registry set revision=revision+1 where source_key=?",m.key());
      db.update("insert into moderation_log(actor,action,subject) values(?,'Source Manager',?)",
          actor,action+" "+m.key()+" v"+request.version);
    });
    return items.preview();
  }

  // Explicit personal sources take precedence. A different feed key starts a new Lily baseline.
  void selectEdition(String uid) {
    db.update("""
        update catalogue set managed_summary=(select synopsis from source_registry
          where edition_uid=? and state='active' and synopsis is not null order by priority,source_key limit 1),
          managed_feed=(select concat('registry:',live_id) from source_registry
          where edition_uid=? and state='active' and link_url is null order by priority,source_key limit 1),
          managed_link=(select link_url from source_registry
          where edition_uid=? and state='active' and link_url is not null order by priority,source_key limit 1)
        where edition_uid=?
        """,uid,uid,uid,uid);
  }

  @Scheduled(initialDelay=90000,fixedDelay=90000)
  synchronized void refreshManaged(){
    if(!provider.enabled() || window.idle())return;
    var due=db.queryForList("""
        select source_key,live_id from source_registry where state='active' and due<=now()
        order by due limit 1
        """);
    if(due.isEmpty())return;
    String key=(String)due.getFirst().get("source_key");
    long version=((Number)due.getFirst().get("live_id")).longValue();
    if(db.update("update source_registry set due=timestampadd(hour,6,now()) where source_key=? and live_id=? and due<=now()",
        key,version)!=1)return;
    try {
      var m=mapping(key,version);
      String feed="registry:"+version;
      var rows=fetch(m).items;
      var old=releases.read(feed);
      String previous=Releases.highest(old);
      check(previous!=null && rows.stream().anyMatch(r->previous.equals(r.label())),"Review changed listing.");
      tx.executeWithoutResult(s->{
        if(db.update("""
            update source_registry set checked=now(),problem=null,due=timestampadd(hour,?,now())
            where source_key=? and state='active' and live_id=?
            """,m.hours(),key,version)==1) {
          var combined=new ArrayList<>(rows);
          combined.addAll(old);
          releases.store(feed,Releases.sorted(combined).stream().limit(500).toList(),null);
        }
      });
    }catch(Exception failure){
      db.update("update source_registry set problem='Unavailable or changed listing. Last good releases retained.' where source_key=? and live_id=?",key,version);
    }
  }
}
