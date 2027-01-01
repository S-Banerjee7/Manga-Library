package com.mangavault.moriarty;

import com.mangavault.auth.Owner;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/moriarty/registry")
@RequiredArgsConstructor
class Registry {
  final Router router;
  final Owner owner;
  final Governance policy;
  final JdbcTemplate db;
  record Route(String provider,String model,String specialty,int priority,boolean enabled,boolean retired,
               boolean approved,int ceiling,long revision,boolean freeAccount){
    Route(String p,String m,String s,int priority,boolean e,boolean r,boolean a,int c,long revision){
      this(p,m,s,priority,e,r,a,c,revision,a);
    }
  }
  static boolean compatible(String provider,String model){
    if(model==null||model.length()>140||provider==null)return false;
    String id="[a-zA-Z0-9_-]{1,48}/[a-zA-Z0-9._-]{1,85}";
    return switch(provider){
      case "openrouter" -> model.matches(id+":free");
      case "groq" -> model.matches(id)||model.matches("[a-zA-Z0-9_-][a-zA-Z0-9._-]{1,80}");
      case "cloudflare" -> model.matches("@cf/"+id);
      default -> false;
    };
  }
  @GetMapping
  Object registryStatus(){
    return Map.of("options",policy.options(),"routes",policy.routes(),"keys",router.keys(),"checks",db.queryForList("select provider,model,capability,result,checked from route_checks"),
      "metrics",db.queryForList("""
        select datediff(utc_date(),date(opened)) days_ago,provider,model,task,channel,outcome,count(*) attempts,round(avg(elapsed_ms)) latency,
        sum(input_tokens) inputs,sum(output_tokens) outputs,max(opened) recent
        from model_calls where opened>=date_sub(utc_date(),interval 6 day)
        group by days_ago,provider,model,task,channel,outcome order by recent desc
        """),"coverage",db.queryForMap("""
        select count(distinct edition) editions,count(distinct chapter_id) destinations,
        count(case when chapter_id is null then 1 end) conflicts,
        (select count(*) from catalogue) catalogue from chapter_evidence
        """));
  }
  @PutMapping("/options")
  void changeOptions(@RequestBody Governance.Options o){policy.configure(o);router.cancel();}
  @PutMapping
  @org.springframework.transaction.annotation.Transactional
  void editRoute(@RequestBody Route r){
    if(!compatible(r.provider,r.model)||r.priority<0||r.priority>100||r.ceiling<0||r.ceiling>1000000
        ||!Set.of("General","Reasoning","Fast","Taste").contains(r.specialty)
        ||r.enabled&&(!r.approved||!r.freeAccount||r.retired||!policy.passed(r.provider,r.model,"Text")))throw new IllegalArgumentException("Check the model ID, limits and free account review.");
    if(r.revision==-1){
      db.update("insert into model_routes(provider,model,specialty,priority,ceiling) values(?,?,?,?,?)",
        r.provider,r.model,r.specialty,r.priority,r.ceiling);
    }else if(db.update("""
        update model_routes set specialty=?,priority=?,ceiling=?,enabled=?,retired=?,
        free_account=?,reviewed=if(?,coalesce(reviewed,utc_timestamp()),null),revision=revision+1 where provider=? and model=? and revision=?
        """,r.specialty,r.priority,r.ceiling,r.enabled,r.retired,r.freeAccount,r.approved,r.provider,r.model,r.revision)!=1)
      throw new IllegalStateException();
    if(r.retired||!r.approved||!r.freeAccount)
      db.update("delete from route_checks where provider=? and model=?",r.provider,r.model);
    router.cancel();
  }
  @PostMapping("/test")
  Object testRoute(@RequestBody Route r,@RequestParam(defaultValue="Text") String capability){
    if(!compatible(r.provider,r.model))throw new IllegalArgumentException("Unknown route.");
    if(!Set.of("Text","Vision","Structured","Tools").contains(capability))throw new IllegalArgumentException("Select a supported test.");
    var route=policy.routes().stream().filter(x->x.provider.equals(r.provider)&&x.model.equals(r.model)&&x.revision==r.revision)
        .findFirst().orElseThrow(IllegalStateException::new);
    if(!route.approved||!route.freeAccount||route.retired)return Map.of("result","Review the saved account and policy first");
    String result=router.probe(owner.id(),r.provider,r.model,capability);
    db.update("""
        insert into route_checks(provider,model,capability,result,checked)
        select provider,model,?,?,utc_timestamp() from model_routes where provider=? and model=? and revision=?
        and not retired and reviewed is not null and free_account
        on duplicate key update result=?,checked=utc_timestamp()
        """,capability,result,r.provider,r.model,r.revision,result);
    return Map.of("result",result);
  }
  @PostMapping("/discover")
  Object discoverRoutes(@RequestParam String provider){
    try{return Map.of("models",router.discover(provider));}
    catch(Exception unavailable){throw new IllegalArgumentException("Catalogue unavailable. Check the provider account.");}
  }
}
