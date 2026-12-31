package com.mangavault.moriarty;

import com.mangavault.auth.Owner;
import com.mangavault.common.Characters;
import com.mangavault.importer.Parser;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class Moriarty {
  final Owner owner;
  final Governance policy;
  final Router router;
  final Investigation investigation;
  final com.mangavault.metadata.MatchAssist matches;
  final Insights insights;
  final com.mangavault.telegram.CalendarReport calendar;
  final com.mangavault.library.Library library;

  final JdbcTemplate db;

  @GetMapping("/moriarty")
  Governance.State assistance(){return policy.state(owner.id(),false);}
  @PutMapping("/moriarty")
  void changeAssistance(@RequestBody Governance.Preferences preferences){long id=owner.id();policy.preferences(id,preferences);router.cancel(id);}
  @GetMapping("/moriarty/taste/{manga}")
  Insights.Taste analyseTaste(@PathVariable long manga){
    var s=assistance();
    s.require(s.personal() && s.taste());
    return insights.taste(owner.id(),manga);
  }
  @PostMapping("/moriarty/highlights")
  Object pageHighlights(@RequestBody List<Long> ids){
    var state=assistance();
    state.require(state.taste() && state.personal());
    return insights.highlights(owner.id(),ids);
  }
  record Question(String text,Boolean external,String focus,Long subject,List<String> previous,List<Long> candidates){
    Question(String text,Boolean external,String focus,Long subject){this(text,external,focus,subject,null,null);}
  }
  record Hint(String answer,String route){}
  static Hint guidance(String q){
    String words=q.replace('’',(char)39).replaceAll("[?!.,]","").strip();
    words=words.replaceAll("\\b(?:bithday|brithday|birtday|birth day|bday)\\b","birthday");
    if(words.matches("(?:hello |hey |hi )?(?:who (?:are|r) (?:you|u)|who(?:'s| is) (?:moriarty|the professor)|introduce yourself|what(?:'s| is) your name|hello|hi|hey)"))
      return new Hint("I’m Moriarty, Glypharyn’s professor. Give me two titles to compare, a half-remembered plot, or a puzzle in your library.",null);
    if(words.matches("who(?:'s| is) lily|tell me about lily"))
      return new Hint("Lily is our Telegram librarian. She remembers your place, finds chapters and handles release alerts.","/settings#lily");
    if(words.matches(".*\\b(?:notifications?|alerts?|updates)\\b.*") && words.matches(".*\\b(?:where|manage|change|turn|settings|enable|disable|set)\\b.*"))
      return new Hint("Open Updates in Settings to choose alerts and delivery channels.","/settings#delivery");
    if(words.matches(".*\\b(?:recap|summari[sz]e)\\b.*\\b(?:chapter|ch)\\b.*"))
      return new Hint("I need a source that stops at that chapter. A series synopsis could spoil what follows.",null);
    if(words.matches(".*\\b(your|lily'?s|moriarty'?s) (birthday|birthdays|date of birth)\\b.*")
        || words.matches(".*\\b(you|lily|moriarty) born\\b.*")
        || words.matches(".*\\b(birthday|birthdays|date of birth) of (lily|moriarty)\\b.*")
        || words.matches("(who('s| is) (older|senior|younger)|is (lily|moriarty) (older|younger)|are you (older|younger))( (than )?(you|lily|moriarty)( (or|and) (you|lily|moriarty))?)?"))
      return new Hint(Characters.moriartyReply(),null);
    if(q.contains("welcome tour")||q.contains("onboarding"))return new Hint("Replay the welcome tour from Settings. Your reading position stays put.","/settings#welcome-tour");
    if(q.contains("connect lily")||q.contains("telegram"))return new Hint("Pair a private Telegram chat in Settings. Keep the pairing code to yourself.","/settings#lily");
    if(q.contains("email")||q.contains("gmail"))return new Hint("Open Updates in Settings to choose which emails reach you.","/settings#delivery");
    if(q.contains("chapter manage")||q.contains("missing chapter"))return new Hint("Check the title’s status first. Completed and Dropped titles sit outside Chapter Manager. Then inspect the source and the exact label.","/chapters");
    if(q.contains("create a collection")||q.contains("create collection"))return new Hint("Name the collection in Collections. Then ask me for your unread titles to prepare a selection.","/collections");
    if(q.contains("account settings")||q.contains("account preferences")||q.contains("change password"))
      return new Hint("Open Account in Settings for profile and sign-in options.","/settings#security");
    if(q.contains("how") && (q.contains("taste analysis")||q.contains("recommendation")))
      return new Hint("Open a new edition and choose Taste Analysis. Favourites, ratings, completed titles and feedback shape the estimate. A shared format alone tells me very little.","/picks");
    if(q.contains("undo") && (q.contains("match")||q.contains("collection")))
      return new Hint("Open Action history & undo. Select the approved changes and check for later edits.","/settings#moriarty");
    if(q.contains("privacy")||q.contains("preference"))return new Hint("In Settings, choose whether to use Moriarty and external AI.","/settings#moriarty");
    if(q.contains("trending"))return new Hint("Global follows source charts. Local tracks chapter increases in the shared pool. Neither measures your taste.","/discover/manga?sort=trending");
    if(q.contains("source management")||q.contains("match review"))return new Hint("Compare format, aliases and chapter labels. A familiar name alone is thin evidence.","/review");
    return null;
  }
  @PostMapping("/moriarty/ask")
  Object askMoriarty(@RequestBody Question request){
    long id=owner.id();
    var s=assistance();
    if(request.focus!=null && !request.focus.equals("chat")){
      s.require(Boolean.TRUE.equals(request.external) && request.subject!=null);
      return investigation.inspect(id,s,request.focus,request.subject);
    }
    s.require(s.guide());
    if(request.text==null || request.text.isBlank() || request.text.length()>240)
      throw new IllegalArgumentException("Use a short question, up to 240 characters.");
    return converse(id,s,request,false);
  }
  Object converse(long id,Governance.State s,Question request,boolean lily){
    String text=request.text.strip();
    String q=Parser.key(text);
    if(!q.startsWith("find ") && q.matches(".*\\b(week|month|year)\\b.*") &&
        q.matches(".*\\b(my (reading|activity|stats|progress|analytics)|did i read|have i read|chapters gained|chapter increases|release stats|reading activity)\\b.*")){
      s.require(s.personal());
      var period=q.matches(".*\\bweek\\b.*")?"week":q.matches(".*\\byear\\b.*")?"year":"month";
      boolean releases=q.contains("release stats")||q.contains("chapter increases");
      return new Hint(calendar.comparison(id,period,releases),releases?"/updates":"/history");
    }
    if(!q.startsWith("find ")){
      var hint=guidance(q);
      if(hint!=null)return hint;
    }
    List<Long> subjects=request.subject!=null?List.of(request.subject):
      q.matches("^(which|does |how |compare them|are they|what about|tell me|why |would |is it|any of).*")&&request.candidates!=null?
      request.candidates.stream().filter(Objects::nonNull).distinct().limit(8).toList():List.of();
    boolean analyse=s.external() && !Boolean.FALSE.equals(request.external);
    String recent=request.previous==null?"":String.join(" / ",request.previous.stream().filter(Objects::nonNull)
        .limit(4).map(v->Investigation.clip(v,160)).toList());
    String input=(recent.isBlank()?"":"Earlier questions: "+recent+"\n")+"Current question: "+text;
    if(!subjects.isEmpty()){
      var evidence=new ArrayList<Object>();
      for(long subject:subjects){
        Map<String,Object> facts;
        try{facts=new LinkedHashMap<>(investigation.catalogue(subject));}
        catch(org.springframework.dao.EmptyResultDataAccessException unavailable){
          return new Hint("That selection is no longer available. Search again to refresh the list.",null);
        }
        if(s.personal())facts.put("reading",db.queryForList("select chapter,status from entries where owner=? and manga=?",id,subject));
        evidence.add(facts);
      }
      if(analyse){
        var result=router.explain(id,subjects.size()>1?Prompts.COMPARE:lily?Prompts.LILY:Prompts.DISCOVER,input,evidence);
        if(result.assisted())return Map.of("answer",result.answer(),"assisted",true);
      }
      var row=(Map<?,?>)evidence.getFirst();
      return new Hint(row.get("title")+" · "+row.get("format")+" · "+Objects.toString(row.get("publication"),"Unknown status")+
          ". "+Objects.toString(row.get("genres"),"")+"\nI can’t verify more from this record alone.",null);
    }
    if(q.matches("^(?:why|what|who|how|where|when|can you|could you|is there|does|will|do you|are you|tell me|is it)\\b.*")
        && !q.contains("my ")&&!q.contains("unread")&&!q.contains("compare")&&!q.contains("similar")&&!q.contains("recommend")){
      if(analyse){
        var result=router.explain(id,lily?Prompts.LILY:Prompts.GUIDE,input,List.of("Glypharyn tracks reading progress, chapters, collections and alerts. Discover searches by title. Settings controls updates, time zone and linked chats."));
        if(result.assisted())return Map.of("answer",result.answer(),"assisted",true);
      }
      return new Hint("Are you asking about a title or a setting? Try “Find” followed by a title, or “Where do I change alerts?”",null);
    }
    var local=answer(id,s,new Question(text,false,null,null));
    if(!analyse)return local;
    try{return investigation.chat(id,request.previous==null||request.previous.isEmpty()?text:input,local);}
    catch(RuntimeException unavailable){return local;}
  }
  public record Response(String answer,List<String> titles,List<Long> ids){}
  public Response telegram(long id,String question,boolean professor,List<String> recent,List<Long> ids){
    var state=policy.state(id,false,true);
    state.require(state.guide()&&(!professor||policy.options().professor()));
    Object local=ScopedValue.where(Router.TELEGRAM,true).where(Router.LIBRARIAN,!professor).call(()->converse(id,state,
      new Question(Investigation.clip(question,240),state.external(),"chat",null,recent,ids),!professor));
    if(local instanceof Hint hint)return new Response(hint.answer,List.of(),List.of());
    var result=(Map<?,?>)local;
    var names=new ArrayList<String>();
    var selected=new ArrayList<Long>();
    if(result.get("hits") instanceof List<?> rows)for(Object row:rows){
      if(row instanceof Insights.Hit h){names.add(h.title());selected.add(h.id());}
      else if(row instanceof Map<?,?> m&&m.get("id") instanceof Number n){names.add(Objects.toString(m.get("title")));selected.add(n.longValue());}
    }
    if(result.get("entries") instanceof List<?> entries)for(Object e:entries)
      if(e instanceof Map<?,?> m)names.add(Objects.toString(m.get("title"))+" · "+Objects.toString(m.get("chapter"),""));
    return new Response(Objects.toString(result.get("answer")),names,selected);
  }
  private Object answer(long id,Governance.State s,Question request){
    String q=Parser.key(request.text);
    q=q.replaceFirst("^(?:please )?(?:show me |list |what are |can you find |which are )?(?:all )?my (?:finished|completed)(?: titles| series| books)?[?]?$","my completed")
        .replaceFirst("^(?:show me |list |what are )?(?:my )?(?:reading statistics|reading stats)[?]?$","my stats")
        .replaceFirst("^(?:please )?(?:suggest|recommend)(?! me) ","recommend me ")
        .replaceFirst("^(?:find|show me|list) (.+) (?:in|from) my (?:shelf|library)[?]?$","my library $1")
        .replaceFirst("^(?:make|prepare|create) (?:a )?(?:reading list|collection) (?:of|from|with) (?:my )?","my library ");
    if(!q.contains("unread chapter") && (q.startsWith("my library") || q.startsWith("search my library") || q.startsWith("in my library"))){
      s.require(s.personal());
      var filters=new HashMap<String,String>();
      filters.put("size","12");
      String query=q.replaceFirst("^(search |in )?my library[ :] *(for )?","").strip();
      if(q.equals("my library"))query="";
      var keywords=new ArrayList<String>();
      for(var word:query.split(" +")){
        switch(word){
          case "unread","started" -> filters.put(word,"true");
          case "favourite","favorite","favourites","favorites" -> filters.put("favorite","true");
          case "novel","manhwa","manga","manhua" -> filters.put("format",word);
          case "completed","dropped","reading","rereading" -> filters.put("status",Character.toUpperCase(word.charAt(0))+word.substring(1));
          default -> keywords.add(word);
        }
      }
      filters.put("q",String.join(" ",keywords));
      var page=library.list(id,filters);
      var entries=page.rows().stream().map(row->Map.of("id",row.get("id"),"title",row.get("title"),
          "revision",row.get("revision"),"shelves",Objects.toString(row.get("shelves"),""))).toList();
      return Map.of("answer",page.total()+" matching titles in your library. Showing up to twelve.",
          "entries",entries,"route","/library");
    }
    if(q.matches("(show |list |my )?(completed|dropped|reading|rereading)( manhwa| manga| novel| manhua)?( rated above (four|4))?")){
      String status=q.replaceFirst("^(show |list |my )?","").split(" ")[0];
      String format=List.of("manga","manhwa","manhua","novel").stream().filter(q::contains).findFirst().orElse("");
      s.require(s.personal());
      var rows=db.queryForList("""
          select e.id,e.title,e.revision,e.shelves,e.chapter from entries e left join catalogue c on e.manga=c.id
          where e.owner=? and lower(e.status)=? and (?='' or coalesce(nullif(e.edition,''),c.format)=?)
          and (? or e.rating>4) order by e.modified desc,e.id limit 12
          """,id,status,format,format,!q.contains("rated above"));
      return Map.of("answer",rows.isEmpty()?"No matching titles.":"Recent matches from your shelf.","entries",rows,"route","/library");
    }
    if(q.startsWith("compare ") || q.contains("similar to ") || q.startsWith("like ") || q.startsWith("find something like ")
        || q.startsWith("adaptations of ") || q.startsWith("related to "))return insights.related(q);
    if(q.contains("catalogue health") || q.contains("provider settings") || q.contains("case files")){
      if("ADMIN".equals(db.queryForObject("select role from accounts where id=?",String.class,id)))
        return new Hint("Inspect the edition and source evidence before approving a shared correction.","/admin?tab=moriarty");
      return new Hint("Ask an administrator to review shared catalogue data.",null);
    }
    if(!q.startsWith("find ") || q.contains("unread chapter")){
      var hint=guidance(q);
      if(hint!=null)return hint;
      if(q.contains("my stats")||q.contains("my statistics")||q.contains("my analytics")){
        s.require(s.personal());
        var stats=db.queryForMap("select count(*) total,count(case when status='Completed' then 1 end) finished from entries where owner=?",id);
        return new Hint(stats.get("finished")+" completed out of "+stats.get("total")+" titles. Analytics separates reading activity from new releases.","/analytics");
      }
      if(q.contains("for you")||q.contains("my picks")||q.contains("recommend me")){
        s.require(s.personal());
        var picks=insights.picks(id,q);
        var themes=Prompts.themes(Insights.filters(q).terms());
        if(Boolean.TRUE.equals(request.external) && s.external() && picks.size()>1 && !themes.isEmpty()){
          var result=router.order(id,Prompts.PICKS,new Prompts.Evidence(themes,picks.stream()
              .map(h->Prompts.themes(h.get("genres")+" "+h.get("tags")+" "+h.get("format"))).toList()));
          if(result.assisted())return Map.of("answer","I ordered your eligible picks by theme. The reasons come from your shelf.",
              "hits",result.order().stream().map(picks::get).toList(),"route","/picks");
        }
        return Map.of("answer",picks.isEmpty()?"No matching picks yet. Try a broader theme or mark a few favourites.":"These stand out in your current For You selection.","hits",picks,"route","/picks");
      }
      if(q.contains("unread chapter") || q.contains("catch up") || q.contains("new chapters")){
        s.require(s.personal());
        var rows=db.queryForList("""
            select e.id,e.revision,e.title,e.shelves,e.chapter,f.latest from entries e
            left join catalogue c on c.id=e.manga join release_feeds f
            on f.feed_key=coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id))
            where e.owner=? and e.status not in ('Dropped','Completed') and f.latest is not null
            order by f.checked desc,e.id
            """,id).stream().filter(e->com.mangavault.metadata.Releases.ahead((String)e.get("latest"),(String)e.get("chapter")))
            .limit(12).toList();
        return Map.of("entries",rows,"answer",rows.isEmpty()?"No newer indexed chapters found.":"Your position → latest listed chapter. Open a title to check coverage.","route","/chapters");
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
        "No close catalogue match. Try a shorter title or another alias.":
        result.assisted()?"I reordered these catalogue matches by theme.":"These are the closest local matches I found.","route","/explore");
  }

  record ReviewInput(List<Set<Prompts.Signal>> rows,List<Long> entries){}
  @PostMapping("/moriarty/review")
  Router.Result prioritiseReview(@RequestBody ReviewInput request){
    var s=assistance();s.reviewing();s.require(s.external());
    if(request.rows==null || request.rows.stream().anyMatch(r->r==null || r.isEmpty() ||
        r.stream().anyMatch(v->v==null || v.ordinal()<Prompts.Signal.EXACT.ordinal())))
      throw new IllegalArgumentException("Check the review evidence.");
    if(request.entries!=null){
      long actor=owner.id();
      if(request.entries.isEmpty() || request.entries.size()>12 || request.entries.size()!=request.rows.size()
          || new HashSet<>(request.entries).size()!=request.entries.size())throw new IllegalArgumentException("Check the selection.");
      var cases=new ArrayList<Object>();
      for(Long entry:request.entries){
        var row=db.queryForMap("select title,edition,chapter,revision from entries where id=? and owner=? and manga is null and sync_state='review'",entry,actor);
        var evidence=matches.evidence(actor,entry,((Number)row.get("revision")).longValue());
        if(evidence==null)throw new IllegalArgumentException("Refresh the preview before investigating.");
        cases.add(Map.of("title",Investigation.clip(row.get("title"),120),"edition",Investigation.clip(row.get("edition"),24),
            "chapter",Investigation.clip(row.get("chapter"),60),"flags",request.rows.get(cases.size()),"choices",evidence));
      }
      return router.explain(actor,Prompts.MATCH,"Review the supplied matching candidates. Defer every blocked or uncertain match.",cases);
    }
    return router.order(owner.id(),Prompts.REVIEW,new Prompts.Evidence(Set.of(),request.rows));
  }

  @GetMapping("/admin/moriarty")
  Object intelligenceStatus(){
    var c=policy.controls();
    return Map.of("controls",c,"health",router.status(),
        "readers",db.queryForList("""
            select a.id,coalesce(a.display_name,'Reader') label,r.cap,
              if(r.reset_day=utc_date(),r.reset_at_count,0) +
              (select count(*) from model_calls m where m.actor=a.id and m.opened>=utc_date()
                and m.outcome not in ('Success','Running')) credited from accounts a
            left join moriarty_reader r on r.owner=a.id where a.role<>'ADMIN' order by a.id
            """),"usage",db.queryForList("select actor,provider,task,attempts from moriarty_usage where day_utc=utc_date()"));
  }
  @PutMapping("/admin/moriarty")
  void configureIntelligence(@RequestBody Governance.Controls controls){policy.configure(controls);router.cancel();}
  @PostMapping("/admin/moriarty/cancel")
  void cancelInference(){router.cancel();}
  @PostMapping("/admin/moriarty/reset/{reader}")
  void resetAllowance(@PathVariable long reader){policy.reset(reader);}
  @PutMapping("/admin/moriarty/limit")
  void changeBudget(@RequestBody Governance.Limit change){policy.limit(change);}
}
