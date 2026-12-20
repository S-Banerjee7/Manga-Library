package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import com.mangavault.metadata.MetadataProvider.Comic;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/discover/chart-sources")
class GlobalCharts {
  final JdbcTemplate db;
  final MangaBaka mb;
  final ReleaseClient mu;
  final Catalogue catalogue;
  final SourceOptions options;

  static final List<String> SUPPORTED=List.of("mu","mb","kitsu");
  record Options(List<String> sources,List<String> available){}
  record Selection(List<String> sources,List<String> previous){}
  record Chart(List<Long> ids,List<String> labels){}
  final Cache<String,List<Comic>> feeds=Caffeine.newBuilder().maximumSize(5)
      .expireAfterWrite(Duration.ofMinutes(45)).build();
  final Cache<String,Chart> pages=Caffeine.newBuilder().maximumSize(24)
      .expireAfterWrite(Duration.ofMinutes(15)).build();

  @GetMapping
  Options settings(){
    String value=db.queryForObject("select sources from chart_settings where id=1",String.class);
    boolean third=options.settings().kitsu();
    return new Options(value.isEmpty()?List.of():List.of(value.split(",")),
      SUPPORTED.stream().filter(k->mb.enabled()&&MangaBaka.allowed(k)&&(!k.equals("kitsu")||third)).toList());
  }
  static boolean valid(List<String> ids){
    return ids!=null&&ids.size()<=SUPPORTED.size()&&new HashSet<>(ids).size()==ids.size()
        &&ids.stream().allMatch(k->k!=null&&SUPPORTED.contains(k));
  }
  @PostMapping
  Options update(@RequestBody Selection change){
    if(!valid(change.sources)||!valid(change.previous))throw new IllegalArgumentException("Choose supported charts.");
    for(var key:change.sources)if(!change.previous.contains(key)){
      if(!settings().available.contains(key))throw new IllegalArgumentException("Source disabled by the administrator.");
      try{
        var results=switch(key){
          case "kitsu" -> options.kitsu.popular();
          case "mb" -> mb.rising();
          default -> mu.browse("manga",1,"","week_pos").items();
        };
        if(results.isEmpty())throw new IllegalStateException();
      }catch(RuntimeException e){throw new IllegalArgumentException("Chart test failed. Previous sources kept.");}
    }
    if(db.update("update chart_settings set sources=? where id=1 and sources=?",
        String.join(",",change.sources),String.join(",",change.previous))!=1)
      throw new IllegalArgumentException("Someone else updated the sources. Review and try again.");
    String actor=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getName();
    db.update("insert into moderation_log(actor,action,subject) select id,'Global charts',? from accounts where username=? and role='ADMIN'",
        String.join(", ",change.sources),actor);
    db.update("insert into staff_events(actor_id,action,flag_id) select id,'Global charts',0 from accounts where username=? and role='MODERATOR'",actor);
    return settings();
  }

  // Only a fixed source and shelf can reach either HTTP client. No account or search input.
  List<Comic> fetch(String source,String format){
    if(source.equals("kitsu"))return options.kitsu.popular().stream().filter(c->format.equals(c.format())).toList();
    if(source.equals("mb"))return feeds.get("mb",k->mb.rising()).stream().filter(c->format.equals(c.format())).toList();
    return feeds.get("mu:"+format,k->mu.browse(format,1,"","week_pos").items());
  }

  static List<Comic> combine(List<List<Comic>> lists){
    var out=new ArrayList<Comic>();
    var seen=new HashSet<String>();
    for(int i=0;i<25;i++)for(var list:lists)if(i<list.size()){
      var c=list.get(i);
      String key=c.muId()==null?"id:"+c.id():"mu:"+c.muId();
      if(seen.add(key))out.add(c);
    }
    return out;
  }

  Chart chart(String format){
    if(!Discovery.FORMATS.contains(format))throw new IllegalArgumentException("Choose a format.");
    var options=settings();
    var active=options.sources.stream().filter(options.available::contains).toList();
    if(active.isEmpty())return new Chart(List.of(),List.of("No global sources enabled"));
    String key=format+":"+String.join(",",active);
    return pages.get(key,unused->load(format,active));
  }

  Chart load(String format,List<String> active){
    var labels=new ArrayList<String>();
    var lists=new ArrayList<List<Comic>>();
    try(var executor=Executors.newVirtualThreadPerTaskExecutor()){
      var pending=new LinkedHashMap<String,CompletableFuture<List<Comic>>>();
      for(String source:active)
        pending.put(source,CompletableFuture.supplyAsync(()->fetch(source,format),executor));
      pending.forEach((source,result)->{
        String name=source.equals("kitsu")?"Kitsu Popular":source.equals("mb")?"MangaBaka Rising":"MangaUpdates Weekly";
        try{
          var list=result.join();
          lists.add(list);
          if(!list.isEmpty())labels.add(name);
        }catch(CompletionException unavailable){labels.add(name+" unavailable");}
      });
    }
    if(labels.isEmpty())labels.add("No global picks for this format");
    var ids=catalogue.chartIds(combine(lists));
    return new Chart(List.copyOf(new LinkedHashSet<>(ids)),List.copyOf(labels));
  }
}
