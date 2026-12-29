package com.mangavault.moriarty;

import com.mangavault.auth.Owner;
import com.mangavault.common.Characters;
import com.mangavault.importer.Parser;
import com.mangavault.recommendation.Ranking;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class Moriarty {
  final Owner owner;
  final Governance policy;
  final Router router;
  final Insights insights;
  final Ranking ranking;
  final JdbcTemplate db;

  @GetMapping("/moriarty")
  Governance.State assistance(){return policy.state(owner.id(),false);}
  @PutMapping("/moriarty")
  void changeAssistance(@RequestBody Governance.Preferences preferences){policy.preferences(owner.id(),preferences);}
  @GetMapping("/moriarty/taste/{manga}")
  Insights.Taste analyseTaste(@PathVariable long manga){
    var s=assistance();
    s.require(s.personal() && s.taste());
    return insights.taste(owner.id(),manga);
  }
  record Question(String text,Boolean external){}
  record Hint(String answer,String route){}
  static Hint guidance(String q){
    if(q.matches(".*\\b(birthday|birthdays|born|older|seniority)\\b.*") &&
        (q.contains("lily")||q.contains("moriarty")||q.contains("your")||q.contains("you ")))
      return new Hint(Characters.moriartyReply(),null);
    if(q.contains("welcome tour")||q.contains("onboarding"))return new Hint("Replay the welcome tour from Settings. Your reading position stays put.","/settings#welcome-tour");
    if(q.contains("connect lily")||q.contains("telegram"))return new Hint("Pair a private Telegram chat in Settings. Keep the pairing code to yourself.","/settings#lily");
    if(q.contains("email")||q.contains("gmail"))return new Hint("Open Updates in Settings to choose which emails reach you.","/settings#delivery");
    if(q.contains("chapter manage")||q.contains("missing chapter"))return new Hint("Check the title’s status first. Completed and Dropped titles sit outside Chapter Manager. Then inspect the source and the exact label.","/chapters");
    if(q.contains("create a collection")||q.contains("create collection"))return new Hint("Name the collection in Collections. Then ask me for your unread titles to prepare a selection.","/collections");
    if(q.contains("privacy")||q.contains("preference"))return new Hint("Settings lets you switch off personal analysis and external ranking independently.","/settings#moriarty");
    if(q.contains("trending"))return new Hint("Global follows source charts. Local tracks chapter increases in the shared pool. Neither measures your taste.","/discover/manga?sort=trending");
    if(q.contains("source management")||q.contains("match review"))return new Hint("Compare format, aliases and chapter labels. A familiar name alone is thin evidence.","/review");
    return null;
  }
  @PostMapping("/moriarty/ask")
  Object askMoriarty(@RequestBody Question request){
    long id=owner.id();
    var s=assistance();
    s.require(s.guide());
    if(request.text==null || request.text.isBlank() || request.text.length()>240)
      throw new IllegalArgumentException("Use a short question, up to 240 characters.");
    String q=Parser.key(request.text);
    if(!q.startsWith("find ")){
      var hint=guidance(q);
      if(hint!=null)return hint;
      if(q.contains("my stats")||q.contains("my statistics")||q.contains("my analytics")){
        s.require(s.personal());
        var stats=db.queryForMap("select count(*) total,count(case when status='Completed' then 1 end) finished from entries where owner=?",id);
        return new Hint(stats.get("finished")+" completed out of "+stats.get("total")+" titles. Analytics separates reading activity from new releases.","/analytics");
      }
      if(q.contains("for you")||q.contains("my picks")||q.contains("recommend me")){
        s.require(s.personal());
        var picks=ranking.batch(id,"",List.of()).stream().limit(5).toList();
        return Map.of("answer",picks.isEmpty()?"I need more evidence. Mark a few favourites first.":"These stand out in your current For You selection.","hits",picks,"route","/picks");
      }
      if(q.contains("unread")||q.contains("my completed")||q.contains("my favourites")||q.contains("my favorites")){
        s.require(s.personal());
        String filter=q.contains("unread")?"chapter='' and status not in ('Completed','Dropped')":
            q.contains("completed")?"status='Completed'":"favorite=true";
        var rows=db.queryForList("select id,revision,title,shelves from entries where owner=? and "+filter+" order by modified desc,id limit 12",id);
        return Map.of("answer",rows.isEmpty()?"No matching titles on your shelf.":"Up to twelve recent matches. Choose any to add to an existing collection.",
            "entries",rows,"route","/library");
      }
    }
    var result=insights.search(q,Boolean.TRUE.equals(request.external) && s.external(),id);
    return Map.of("hits",result.hits(),"answer",result.hits().isEmpty()?
        "No close match in recent catalogue records. Try a shorter title or another alias.":
        result.assisted()?"I reordered these catalogue matches by theme.":"These are the closest local matches I found.","route","/explore");
  }

  record ReviewInput(List<Set<Prompts.Signal>> rows){}
  @PostMapping("/moriarty/review")
  Router.Result prioritiseReview(@RequestBody ReviewInput request){
    var s=assistance();s.reviewing();s.require(s.external());
    if(request.rows==null || request.rows.stream().anyMatch(r->r==null || r.isEmpty() ||
        r.stream().anyMatch(v->v==null || v.ordinal()<Prompts.Signal.EXACT.ordinal())))
      throw new IllegalArgumentException("Check the review evidence.");
    return router.order(owner.id(),Prompts.REVIEW,new Prompts.Evidence(Set.of(),request.rows));
  }

  @GetMapping("/admin/moriarty")
  Object intelligenceStatus(){
    var c=policy.controls();
    var issues=c.enabled() && c.review()?db.queryForList("""
        select c.edition_uid,c.title,
          case when exists(select 1 from source_registry s where s.edition_uid=c.edition_uid and s.problem is not null)
          then 'Source check failed' when nullif(trim(c.cover),'') is null then 'Missing cover'
          when nullif(trim(coalesce(c.managed_summary,c.summary)),'') is null then 'Missing synopsis'
          else 'Check format' end issue
        from catalogue c where c.edition_uid is not null and (nullif(trim(c.cover),'') is null or nullif(trim(c.format),'') is null
          or nullif(trim(coalesce(c.managed_summary,c.summary)),'') is null
          or exists(select 1 from source_registry s where s.edition_uid=c.edition_uid and s.problem is not null))
        order by c.refreshed desc,c.id limit 24
        """):List.of();
    return Map.of("controls",c,"health",router.status(),"issues",issues,
        "readers",db.queryForList("""
            select a.id,coalesce(a.display_name,'Reader') label,r.cap from accounts a
            left join moriarty_reader r on r.owner=a.id where a.role<>'ADMIN' order by a.id
            """),"usage",db.queryForList("select actor,provider,task,attempts from moriarty_usage where day_utc=utc_date()"));
  }
  @PutMapping("/admin/moriarty")
  void configureIntelligence(@RequestBody Governance.Controls controls){policy.configure(controls);}
  @PutMapping("/admin/moriarty/limit")
  void changeBudget(@RequestBody Governance.Limit change){policy.limit(change);}
}
