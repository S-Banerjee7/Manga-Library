package com.mangavault.moriarty;

import com.github.benmanes.caffeine.cache.*;
import com.mangavault.auth.Owner;
import com.mangavault.metadata.*;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/moriarty/cases")
class CaseFiles {
  final JdbcTemplate db;
  final Owner owner;
  final Governance policy;
  final Catalogue catalogue;
  final MetadataProvider provider;
  // Bits mirror Catalogue.write. Never accept a field name or provider value from the browser.
  static final List<String> FIELDS=List.of("title","aliases","genres","tags","summary","cover","publication","total");
  private final Cache<String,Proposal> proposals=Caffeine.newBuilder().maximumSize(240)
      .expireAfterWrite(Duration.ofMinutes(15)).build();
  record Proposal(String token,long actor,String edition,String stamp,String field,String before,String after,String reason){}
  record CaseSelection(List<String> tokens){}
  record CaseUndo(List<Long> ids){}
  static final String QUERY="""
      select c.*,sha2(cast(json_array(c.title,c.aliases,c.genres,c.tags,c.summary,c.cover,c.format,
        c.publication,c.total,c.managed_summary,c.managed_feed,c.reviewed_fields,c.mu_id,
        (select latest from release_feeds where feed_key=coalesce(c.managed_feed,concat('mu:',c.mu_id))),
        (select max(a.id) from moriarty_cases a where a.edition=c.edition_uid and a.field_name<>'dismiss'),
        (select count(*) from chapter_evidence e where e.edition=c.edition_uid and e.chapter_id is null),
        (select max(s.revision) from source_registry s where s.edition_uid=c.edition_uid),
        (select count(*) from source_registry s where s.edition_uid=c.edition_uid and s.problem is not null)) as char),256) stamp
      from catalogue c
      """;

  void check(boolean lock){
    var s=policy.state(owner.id(),lock);
    s.require(s.review());
  }
  static String clean(String value){return value.strip().replaceAll("\\s+"," ");}
  Proposal offer(Map<String,Object> row,String field,String value,String reason){
    String token=UUID.randomUUID().toString();
    var p=new Proposal(token,owner.id(),(String)row.get("edition_uid"),(String)row.get("stamp"),
        field,Objects.toString(row.get(field),null),value,reason);
    proposals.put(token,p);
    return p;
  }

  @GetMapping
  Object cases(@RequestParam(defaultValue="0") int page){
    check(false);
    if(page<0 || page>50000)throw new IllegalArgumentException("Choose a page.");
    var rows=db.queryForList("""
        with signals as (select c.id,count(*) over(partition by c.title,c.format) copies,
              count(*) over(partition by c.title) namesakes from catalogue c),
        flagged as (
        """+QUERY+"""
          where c.edition_uid is not null)
        select c.id,c.edition_uid,c.title,c.stamp,c.format,c.total,c.publication,
          concat_ws(' · ',if(s.copies>1,'Possible duplicate',null),
          if(s.namesakes>s.copies,'Same title in another format',null),
          if(nullif(trim(c.aliases),'') is null,'No aliases',null),
          if(nullif(trim(c.publication),'') is null,'Unlisted publication status',null),
          if(c.total>0 and exists(select 1 from release_feeds f where f.feed_key=coalesce(c.managed_feed,concat('mu:',c.mu_id))
            and f.latest regexp '^[0-9]{1,9}$' and cast(f.latest as unsigned)<>c.total),'Listed count differs',null),
          if(binary trim(c.title)<>binary c.title or c.title like '%  %','Title spacing',null),
          if(nullif(trim(c.cover),'') is null,'Missing cover',null),
          if(nullif(trim(coalesce(nullif(c.summary,''),c.managed_summary)),'') is null,'Missing synopsis',null),
          if(nullif(trim(c.tags),'') is null,'No tags',null),
          if(c.total is null or c.total<1,'No published count',null),
          if(nullif(trim(c.genres),'') is null,'No genres',null),
          if(nullif(trim(c.format),'') is null,'Unknown format',null),
          if(exists(select 1 from source_registry r where r.edition_uid=c.edition_uid and r.problem is not null),'Source check failed',null),
          if(exists(select 1 from chapter_evidence e where e.edition=c.edition_uid and e.chapter_id is null),'Conflicting chapters',null)
          ) issue
        from flagged c join signals s on s.id=c.id
        where not exists(select 1 from moriarty_cases a where a.edition=c.edition_uid and a.field_name='dismiss'
           and a.approved_value=c.stamp and a.undone is null)
        having issue<>'' order by c.id limit 24 offset ?
        """,page*24);
    for(var row:rows){
      String title=(String)row.get("title");
      row.put("dismiss",offer(row,"dismiss",(String)row.get("stamp"),"Dismiss current findings").token);
      if(!clean(title).isBlank() && !title.equals(clean(title)))row.put("spacing",offer(row,"title",clean(title),"Normalize spacing"));
    }
    return rows;
  }

  @PostMapping("/{edition}/inspect")
  Object inspectCase(@PathVariable UUID edition,@RequestParam(defaultValue="false") boolean refresh){
    check(false);
    var row=db.queryForMap(QUERY+" where c.edition_uid=?",edition.toString());
    long id=((Number)row.get("id")).longValue();
    var choices=new ArrayList<Proposal>();
    String title=(String)row.get("title");
    for(var alias:Objects.toString(row.get("aliases"),"").split(", ")){
      if(!alias.isBlank() && !alias.contains("://") && alias.length()<=500 && !alias.equals(title) && choices.size()<8)
        choices.add(offer(row,"title",alias,"Existing edition alias"));
    }
    if(refresh){
      if(!provider.enabled())throw new IllegalArgumentException("Metadata access is disabled.");
      MetadataProvider.Comic fresh;
      try{fresh=catalogue.refresh(id);}catch(RuntimeException ex){throw new IllegalArgumentException("No verified provider response. Retry later.");}
      if(fresh.id()!=id || !Objects.equals(fresh.format(),row.get("format")) ||
          fresh.muId()!=null && row.get("mu_id")!=null && !fresh.muId().equals(row.get("mu_id")))throw new IllegalStateException();
      String[] next={fresh.title(),fresh.aliases(),fresh.genres(),fresh.tags(),fresh.summary(),fresh.cover(),fresh.publication(),fresh.total()==null || fresh.total()<1?null:fresh.total().toString()};
      for(int i=0;i<next.length;i++){
        String field=FIELDS.get(i),value=next[i];
        if(value==null || value.isBlank() || value.equals(Objects.toString(row.get(field),null)) || value.length()>(i==0?500:14000)
            || field.equals("cover") && !value.startsWith("https://"))continue;
        if(field.equals("cover") && !Covers.allowed(value) &&
            !value.matches("https://cdn[.]mangabaka[.]org/plain/w360/[a-zA-Z0-9_-]+=*[.]jpg"))continue;
        choices.add(offer(row,field,value,"Verified catalogue refresh #"+id));
      }
    }
    var related=db.queryForList("""
        select id,title,format,authors,publication,total,
          case when format<>? then 'Check adaptation or format'
               when ? is not null and cover=? then 'Same cover and name'
               else 'Check edition identity' end reason
        from catalogue c where id<>? and (title=? or find_in_set(?,replace(aliases,', ',','))>0
        or find_in_set(title,replace(?,', ',','))>0)
        and not exists(select 1 from discovery_bans b where b.manga=c.id)
        order by (title=?) desc,id limit 8
        """,row.get("format"),row.get("cover"),row.get("cover"),id,title,title,row.get("aliases"),title);
    var unresolved=db.queryForList("""
        select distinct label from chapter_evidence where edition=? and chapter_id is null
        order by label limit 30
        """,String.class,edition.toString());
    return Map.of("choices",choices,"related",related,"conflicts",unresolved,"sources",db.queryForList("""
        select s.source_key,s.state,s.problem,f.latest,s.checked,s.priority
        from source_registry s left join release_feeds f on f.feed_key=concat('registry:',s.live_id)
        where s.edition_uid=? order by s.priority,s.source_key limit 30
        """,edition.toString()),"origins",db.queryForList("select provider,remote_key from edition_sources where manga=?",id));
  }

  @PostMapping
  @Transactional
  public void resolveCases(@RequestBody CaseSelection request){
    check(true);
    if(request.tokens==null || request.tokens.isEmpty() || request.tokens.size()>24 || request.tokens.stream().anyMatch(Objects::isNull))
      throw new IllegalArgumentException("Select up to 24 findings.");
    var selected=new TreeMap<String,List<Proposal>>();
    for(String token:request.tokens){
      var p=proposals.getIfPresent(token);
      if(p==null || p.actor!=owner.id())throw new IllegalStateException();
      selected.computeIfAbsent(p.edition,k->new ArrayList<>()).add(p);
    }
    String batch=UUID.randomUUID().toString();
    for(var group:selected.entrySet()){
      var row=db.queryForMap(QUERY+" where c.edition_uid=? for update",group.getKey());
      var fields=new HashSet<String>();
      for(var p:group.getValue()){
        if(!p.stamp.equals(row.get("stamp")) || !fields.add(p.field))throw new IllegalStateException();
        boolean pinned=false;
        if(p.field.equals("dismiss")){
          if(group.getValue().size()!=1)throw new IllegalArgumentException("Dismiss or correct each edition separately.");
        }else{
          int bit=bit(p.field);
          pinned=(((Number)row.get("reviewed_fields")).intValue()&bit)!=0;
          // Provider-owned status and totals can change after this correction.
          if(bit>=64)db.update("update catalogue set "+p.field+"=? where edition_uid=?",p.after,p.edition);
          else db.update("update catalogue set "+p.field+"=?,reviewed_fields=reviewed_fields | ? where edition_uid=?",p.after,bit,p.edition);
        }
        db.update("""
            insert into moriarty_cases(batch,actor,edition,field_name,evidence,previous_value,approved_value,was_pinned)
            values(?,?,?,?,?,?,?,?)
            """,batch,p.actor,p.edition,p.field,p.reason,p.before,p.after,pinned);
      }
    }
  }

  static int bit(String field){
    if(!FIELDS.contains(field))throw new IllegalStateException();
    return 1<<FIELDS.indexOf(field);
  }
  @GetMapping("/history")
  Object caseHistory(@RequestParam(defaultValue="0") long before){
    return db.queryForList("""
        select a.*,c.title from moriarty_cases a left join catalogue c on c.edition_uid=a.edition
        where (?=0 or a.id<?) order by a.id desc limit 48
        """,before,before);
  }
  @PostMapping("/undo")
  @Transactional
  public void undoCases(@RequestBody CaseUndo request){
    if(request.ids==null || request.ids.isEmpty() || request.ids.size()>24 || request.ids.stream().anyMatch(Objects::isNull))
      throw new IllegalArgumentException("Select up to 24 changes.");
    policy.state(owner.id(),true);
    for(long id:request.ids.stream().sorted(Comparator.reverseOrder()).toList()){
      var a=db.queryForMap("select * from moriarty_cases where id=? and undone is null for update",id);
      String field=(String)a.get("field_name");
      Object edition=a.get("edition");
      if(!field.equals("dismiss")){
        int bit=bit(field);
        if(!db.queryForList("select id from moriarty_cases where edition=? and field_name=? and id>? and undone is null",edition,field,id).isEmpty())
          throw new IllegalStateException();
        if(bit>=64){
          if(db.update("update catalogue set "+field+"=? where edition_uid=? and binary cast("+field+" as char)=binary ?",
              a.get("previous_value"),edition,a.get("approved_value"))!=1)throw new IllegalStateException();
        }else if(db.update("update catalogue set "+field+"=?,reviewed_fields=if(?,reviewed_fields,reviewed_fields & ~?) "+
            "where edition_uid=? and binary "+field+"=binary ? and reviewed_fields & ?",
            a.get("previous_value"),a.get("was_pinned"),bit,edition,a.get("approved_value"),bit)!=1)throw new IllegalStateException();
      }
      db.update("update moriarty_cases set undone=now(6) where id=?",id);
    }
  }

  @DeleteMapping("/history")
  void pruneCases(){
    db.update("delete from moriarty_cases where undone<timestampadd(day,-30,now()) limit 500");
  }
}
