package com.mangavault.moriarty;

import com.mangavault.metadata.*;
import com.mangavault.library.Library;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Read-only tools. The model can annotate and reorder slots, never construct a URL, row or approval. */
@Service
@RequiredArgsConstructor
class Investigation {
  final Router router;
  final JdbcTemplate db;
  final Insights insights;
  final Library library;
  final Releases releases;
  final ChapterEvidence chapters;

  static String clip(Object value,int max){
    String s=Objects.toString(value,"").replaceAll("\\s+"," ").strip();
    return s.substring(0,Math.min(max,s.length()));
  }
  private Map<String,Object> catalogue(long id){
    return db.queryForMap("""
      select left(title,150) title,format,left(aliases,180) aliases,left(genres,130) genres,left(tags,130) tags,
        left(authors,120) authors,publication,total,left(coalesce(nullif(summary,''),managed_summary),360) synopsis
      from catalogue c where id=? and not exists(select 1 from discovery_bans where manga=c.id)
      """,id);
  }
  static List<String> labels(List<ReleaseClient.Release> items){
    return items.stream().limit(32).map(r->clip(r.label(),42)).toList();
  }
  Object inspect(long actor,Governance.State state,String scope,long subject){
    state.require(state.external());
    var facts=new LinkedHashMap<String,Object>();
    Prompts task;
    switch(scope){
      case "taste" -> {
        state.require(state.taste() && state.personal());
        facts.put("fit",insights.taste(actor,subject));
        facts.put("edition",catalogue(subject));
        task=Prompts.TASTE;
      }
      case "chapters" -> {
        state.reviewing();
        var row=library.one(actor,subject);
        facts.put("format",clip(row.get("format"),28));
        facts.put("primary",labels(releases.read((String)row.get("feed"))));
        var stored=chapters.read(row);
        if(stored!=null){
          facts.put("alternate",labels(stored.items()));
          facts.put("conflicts",stored.conflicts().stream().limit(12).toList());
        }
        task=Prompts.SOURCE;
      }
      case "catalogue","source" -> {
        state.require(state.review());
        if(!"ADMIN".equals(db.queryForObject("select role from accounts where id=?",String.class,actor)))
          throw new IllegalArgumentException("Administrator access required.");
        var edition=catalogue(subject);
        facts.put("edition",edition);
        facts.put("related",db.queryForList("""
            select left(title,140) title,format,left(authors,90) authors,publication,total from catalogue c
            where c.id<>? and (title=? or find_in_set(?,replace(aliases,', ',','))>0)
            and not exists(select 1 from discovery_bans where manga=c.id) limit 6
            """,subject,edition.get("title"),edition.get("title")));
        var lists=new ArrayList<Object>();
        for(var row:db.queryForList("""
            select s.live_id,s.problem is not null unavailable,s.link_url is not null browser_only,s.priority
            from catalogue c join source_registry s on c.edition_uid=s.edition_uid
            where c.id=? and s.state='active' order by s.priority,s.source_key limit 5
            """,subject)){
          var version=row.remove("live_id");
          row.put("labels",labels(releases.read("registry:"+version)));
          lists.add(row);
        }
        facts.put("sources",lists);
        facts.put("evidence",db.queryForList("""
          select label,chapter_id is null conflict from chapter_evidence e join catalogue c on c.edition_uid=e.edition
          where c.id=? order by conflict desc,observed desc limit 32
          """,subject));
        task=scope.equals("source")?Prompts.SOURCE:Prompts.CATALOGUE;
      }
      default -> throw new IllegalArgumentException("Choose an available analysis.");
    }
    var result=router.explain(actor,task,"What does this evidence support and what should I check?",List.of(facts));
    return Map.of("answer",result.assisted()?result.answer()+" "+result.notes().getFirst():
        "External analysis unavailable. Use the local evidence above.","assisted",result.assisted());
  }

  // Use a closed vocabulary for a second local lookup. Keep explicit filters authoritative.
  static String refine(String question,String proposed){
    var original=Insights.filters(question);
    var keywords=new LinkedHashSet<String>();
    for(String word:proposed.toLowerCase(Locale.ROOT).split(" +")){
      var values=Prompts.themes(word);
      if(values.size()!=1 || !values.iterator().next().name().equalsIgnoreCase(word))return "";
      var signal=values.iterator().next();
      if(signal.ordinal()<Prompts.Signal.MANGA.ordinal() && !original.excluded().contains(signal))keywords.add(word);
    }
    if(keywords.isEmpty() || keywords.size()>3)return "";
    for(var theme:Prompts.themes(original.terms()))keywords.add(theme.name().toLowerCase(Locale.ROOT));
    if(original.finished())keywords.add("completed");
    for(var avoided:original.excluded())keywords.add("without "+avoided.name().toLowerCase(Locale.ROOT));
    return String.join(" ",keywords);
  }
  Object chat(long actor,String question,Object local){
    if(local instanceof Moriarty.Hint h){
      if(h.route()==null || h.route().startsWith("/admin"))return local;
      var task=h.route().equals("/analytics")?Prompts.PERSONAL:Prompts.GUIDE;
      var result=router.explain(actor,task,question,List.of(h.answer()));
      return result.assisted()?Map.of("answer",result.answer(),"route",h.route(),"assisted",true):local;
    }
    if(!(local instanceof Map<?,?> map))return local;
    var payload=new LinkedHashMap<String,Object>();
    map.forEach((k,v)->payload.put(k.toString(),v));
    boolean personal=map.containsKey("entries") || "/picks".equals(map.get("route"));
    boolean comparison=question.toLowerCase(Locale.ROOT).startsWith("compare ");
    var task=personal?Prompts.PERSONAL:comparison?Prompts.COMPARE:Prompts.DISCOVER;
    String field=map.containsKey("entries")?"entries":"hits";
    if(!(map.get(field) instanceof List<?> rows))return local;
    if(rows.isEmpty()){
      if(task!=Prompts.DISCOVER || !question.toLowerCase(Locale.ROOT).startsWith("find "))return local;
      var vocabulary=EnumSet.range(Prompts.Signal.ACTION,Prompts.Signal.SLICE);
      var interpretation=router.explain(actor,Prompts.INTERPRET,question,List.of(vocabulary));
      if(!interpretation.assisted())return local;
      String narrowed=refine(question,interpretation.answer());
      if(narrowed.isEmpty())return local;
      var replacements=insights.search(narrowed,false,actor).hits();
      if(replacements.isEmpty())return local;
      return Map.of("hits",replacements,"assisted",true,"answer","No direct match. Related results for “"+narrowed+"”.");
    }
    if(task==Prompts.DISCOVER && rows.getFirst() instanceof Insights.Hit h &&
        question.replaceFirst("(?i)^find ","").strip().equalsIgnoreCase(h.title()))return local;
    var context=new ArrayList<Object>();
    for(Object row:rows){
      if(row instanceof Insights.Hit hit)context.add(catalogue(hit.id()));
      else if(row instanceof Map<?,?> item){
        var facts=new LinkedHashMap<String,Object>();
        if(field.equals("hits"))facts.putAll(catalogue(((Number)item.get("id")).longValue()));
        for(String key:List.of("title","reason","fit","chapter","latest"))
          if(item.get(key)!=null)facts.put(key,clip(item.get(key),160));
        context.add(facts);
      }
    }
    if(rows.size()!=context.size())return local;
    var result=router.explain(actor,task,question,context);
    if(!result.assisted())return local;
    payload.put("assisted",true);
    payload.put("answer",result.answer());
    payload.put(field,result.order().stream().map(rows::get).toList());
    payload.put("notes",result.order().stream().map(result.notes()::get).toList());
    return payload;
  }
}
