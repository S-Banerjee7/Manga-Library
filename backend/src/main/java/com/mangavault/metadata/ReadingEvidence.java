package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import java.net.URI;
import java.time.Duration;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Sequence evidence is separate from the label-sorted discovery index. */
@Service
public class ReadingEvidence {
  private final JdbcTemplate db;
  private final ReleaseClient client;
  private final SeriesPages pages;
  private final MetadataProvider provider;
  private final Cache<String,List<Unit>> fetched=Caffeine.newBuilder().maximumSize(32)
      .expireAfterWrite(Duration.ofMinutes(15)).build();
  public ReadingEvidence(JdbcTemplate db,ReleaseClient client,SeriesPages pages,MetadataProvider provider){
    this.db=db;this.client=client;this.pages=pages;this.provider=provider;
  }

  public record Unit(String label,String identity,List<String> sources) {}
  // Preserve partial page progress across bounded requests. Partial lists are never verified.
  private record Pages(int next,List<Unit> units) {}
  private final Cache<String,Pages> partial=Caffeine.newBuilder().maximumSize(16)
      .expireAfterWrite(Duration.ofMinutes(10)).build();
  private record Link(String key,String url) {}

  private static List<Link> links(JdbcTemplate db,long id,long owner){
    var row=db.queryForList("""
        select e.feed_override,e.source_url,c.managed_feed,c.edition_uid,c.mu_id,e.manga
        from entries e left join catalogue c on c.id=e.manga where e.id=? and e.owner=?
        """,id,owner);
    if(row.isEmpty())return List.of();
    var e=row.getFirst();
    String explicit=Objects.toString(e.get("feed_override"),"");
    if("off".equals(explicit)||explicit.startsWith("local:"))return List.of();
    var keys=new LinkedHashSet<String>();
    if(!explicit.isEmpty())keys.add(explicit);
    // The current canonical adapters prove English IDs only. Never mix a
    // different managed language into the pass or verify a template link.
    if(e.get("managed_feed") instanceof String managed&&!managed.startsWith("registry:"))keys.add(managed);
    if(e.get("mu_id")!=null)keys.add("mu:"+e.get("mu_id"));
    if(e.get("edition_uid")!=null){
      keys.addAll(db.queryForList("""
          select concat('registry:',s.live_id) from source_registry s
          join source_versions v on v.id=s.live_id and v.source_key=s.source_key
          where s.edition_uid=? and s.state='active' and s.problem is null and s.link_url is null
          and v.tested is not null and lower(json_unquote(json_extract(v.config_json,'$.language')))='en'
          and (json_unquote(json_extract(v.config_json,'$.method'))='series'
            or json_unquote(json_extract(v.config_json,'$.chapter'))='{link}')
          order by s.priority,s.source_key
          """,String.class,e.get("edition_uid")));
      if(explicit.isEmpty()&&e.get("managed_feed") instanceof String feed&&feed.startsWith("registry:")
          &&!keys.contains(feed)&&db.queryForList("""
            select id from source_versions where concat('registry:',id)=?
            and lower(json_unquote(json_extract(config_json,'$.language')))='en'
            """,Long.class,feed).isEmpty())return List.of();
      String key=Objects.toString(e.get("mu_id")==null?"mb:"+e.get("manga"):"mu:"+e.get("mu_id"));
      var matches=db.queryForList("""
          select distinct series from chapter_evidence where edition=? and source_key=? limit 2
          """,String.class,e.get("edition_uid"),key);
      if(matches.size()==1)keys.add("dex:"+matches.getFirst());
    }
    return keys.stream().map(k->new Link(k,k.equals(explicit)?(String)e.get("source_url"):null)).toList();
  }

  // Called before the entry lock. Never pass a reader, title, position or count to a source.
  public void prepare(long owner,long id){
    if(!provider.enabled())return;
    long deadline=System.nanoTime()+Duration.ofSeconds(8).toNanos();
    for(var link:links(db,id,owner)){
      String key=link.key();
      boolean dex=key.startsWith("dex:") && ReleaseClient.dexReader(key.substring(4),"en")!=null;
      boolean wt=key.startsWith("wt:") && link.url()!=null && key.equals(ReleaseClient.identify(link.url()));
      if(!(dex||wt)||!MangaBaka.allowed(dex?"dex":"wt")||fetched.getIfPresent(key)!=null)continue;
      try {
        var resume=partial.getIfPresent(key);
        var list=resume==null?new ArrayList<Unit>():new ArrayList<>(resume.units());
        for(int page=resume==null?1:resume.next();page<=100;page++){
          if(System.nanoTime()>=deadline){
            partial.put(key,new Pages(page,List.copyOf(list)));
            break;
          }
          var batch=dex?client.page(key,page,true):pages.evidencePage(link.url(),page);
          for(var release:batch.items()){
            Unit unit=unit(key,release.label(),release.readerUrl());
            if(unit==null)throw new IllegalArgumentException();
            list.add(unit);
          }
          if(list.size()>10000)break;
          if(!batch.more()){
            Collections.reverse(list);
            fetched.put(key,List.copyOf(list));
            partial.invalidate(key);
            break;
          }
          if(batch.items().isEmpty())break;
        }
      }catch(RuntimeException unavailable){
        partial.invalidate(key);
        // Incomplete pages cannot prove coverage. Keep any previously checked list.
      }
    }
  }

  static Unit unit(String key,String label,String url){
    if(label==null||label.isBlank()||label.length()>100||url==null)return null;
    String id=url.substring(url.lastIndexOf('/')+1);
    if((key.startsWith("dex:")||key.startsWith("registry:"))&&url.equals(ReleaseClient.dexReader(id,"en")))
      return new Unit(label,"dex:en:"+id.toLowerCase(Locale.ROOT),List.of(key));
    if((key.startsWith("wt:")||key.startsWith("registry:"))&&url.equals(SeriesPages.reader(url,true))){
      var query=URI.create(url).getRawQuery();
      var parts=new HashMap<String,String>();
      for(String p:query.split("&")){
        var kv=p.split("=",2);
        if(kv.length==2 && parts.put(kv[0],kv[1])!=null)return null;
      }
      String title=parts.get("title_no"),episode=parts.get("episode_no");
      if(title!=null && episode!=null && title.matches("[0-9]+") && episode.matches("[0-9]+"))
        return new Unit(label,"wt:en:"+title+":"+episode,List.of(key));
    }
    return null;
  }

  public boolean loading(long id,long owner){
    return links(db,id,owner).stream().anyMatch(link->partial.getIfPresent(link.key())!=null);
  }

  public List<Unit> sequence(long id,long owner){
    var lists=new ArrayList<List<Unit>>();
    for(var link:links(db,id,owner)){
      String key=link.key();
      var raw=fetched.getIfPresent(key);
      if(raw!=null){lists.add(raw);continue;}
      var rows=db.queryForList("""
          select jt.lbl,jt.link_url from release_feeds f join json_table(f.releases,'$[*]'
          columns(seq for ordinality,lbl varchar(100) path '$.label',link_url varchar(1800) path '$.readerUrl')) jt on true
          where f.feed_key=? and f.checked is not null and f.next_page is null and f.problem is null
          order by jt.seq desc limit 10001
          """,key);
      if(rows.size()>10000)continue;
      var list=new ArrayList<Unit>();
      for(var row:rows){
        var item=unit(key,(String)row.get("lbl"),(String)row.get("link_url"));
        if(item==null){list.clear();break;}
        list.add(item);
      }
      if(!list.isEmpty())lists.add(list);
    }
    return merge(lists);
  }

  /** A unique topological order is required. A tie or cycle is unresolved. */
  static List<Unit> merge(List<List<Unit>> lists){
    var units=new HashMap<String,Unit>();
    var labels=new HashMap<String,String>();
    var edges=new HashMap<String,Set<String>>();
    var count=new HashMap<String,Integer>();
    for(var list:lists){
      String last=null;
      for(var unit:list){
        String id=unit.identity();
        String existing=labels.putIfAbsent(unit.label(),id);
        if(existing!=null&&!existing.equals(id))return List.of();
        var prior=units.putIfAbsent(id,unit);
        if(prior!=null){
          if(!prior.label().equals(unit.label()))return List.of();
          var sources=new LinkedHashSet<>(prior.sources());
          sources.addAll(unit.sources());
          units.put(id,new Unit(unit.label(),id,List.copyOf(sources)));
        }
        count.putIfAbsent(id,0);
        if(last!=null&&!last.equals(id)&&edges.computeIfAbsent(last,k->new HashSet<>()).add(id))
          count.merge(id,1,Integer::sum);
        last=id;
      }
    }
    var ready=new ArrayDeque<String>();
    count.forEach((k,n)->{if(n==0)ready.add(k);});
    var result=new ArrayList<Unit>();
    while(ready.size()==1){
      String id=ready.remove();
      result.add(units.get(id));
      for(String next:edges.getOrDefault(id,Set.of()))if(count.merge(next,-1,Integer::sum)==0)ready.add(next);
    }
    return result.size()==units.size()?List.copyOf(result):List.of();
  }
}
