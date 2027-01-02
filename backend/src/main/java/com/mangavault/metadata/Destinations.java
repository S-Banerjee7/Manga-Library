package com.mangavault.metadata;

import static com.mangavault.metadata.SourceMapping.check;
import com.mangavault.auth.Owner;
import com.mangavault.metadata.ReleaseClient.Release;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

/** Routing only. No changes to tracking, release order, evidence or reading credit. */
@Service
@RequiredArgsConstructor
public class Destinations {
  final JdbcTemplate db;
  final ObjectMapper json;

  record Pin(String key,String identity) {}
  record Choices(String stamp,Map<String,Map<String,Pin>> editions) {}
  record Option(String key,String name,List<String> labels) {}
  record Decision(String label,String url,String ask,String via) {}
  record Panel(String edition,String language,String stamp,long revision,List<Option> options,
               Map<String,String> selected,List<Decision> decisions) {}
  record Provider(String key,String name,boolean healthy,Map<String,String> urls) {}
  record Context(String uid,String language,long revision,Choices mine,Choices defaults,List<Provider> providers) {
    String scope(){return uid+"/"+language;}
    Map<String,Pin> pins(boolean shared){
      return (shared?defaults:mine).editions.getOrDefault(scope(),Map.of());
    }
    String token(boolean shared){
      // Include the displayed sources so a refresh between preview and save
      // cannot silently pin a replaced destination. This is a revision, not an authorization token.
      var state=new StringBuilder(scope()).append('|').append(shared?"shared":mine.stamp).append('|').append(defaults.stamp);
      for(var p:providers){
        state.append('|').append(p.key).append('|').append(p.healthy).append('|').append(p.name);
        p.urls.forEach((label,url)->state.append('|').append(label.length()).append(':').append(label).append('|').append(url));
      }
      return UUID.nameUUIDFromBytes(state.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }
  }

  static Choices parse(ObjectMapper json,String raw){
    if(raw==null)return new Choices("",Map.of());
    check(raw.length()<=2000000,"Too many saved destinations.");
    var saved=json.readValue(raw,Choices.class);
    check(saved!=null&&saved.editions!=null&&saved.stamp!=null&&saved.stamp.matches("[a-f0-9-]{36}"),"Invalid source settings.");
    int size=0;
    for(var group:saved.editions.entrySet()){
      check(group.getKey().matches("[a-f0-9-]{36}/[a-z]{2,3}(-[a-z]{2,4})?")&&group.getValue()!=null,
          "Invalid source edition.");
      for(var row:group.getValue().entrySet()){
        Pin p=row.getValue();
        check(++size<=10000&&row.getKey().length()<=100&&p!=null&&p.key!=null&&p.key.matches("[a-z][a-z0-9_]{1,31}")
            &&p.identity!=null&&(row.getKey().isEmpty()?p.identity.isEmpty():p.identity.matches("[a-f0-9-]{36}")),
            "Invalid source choice.");
      }
    }
    return saved;
  }

  public static void restore(JdbcTemplate db,ObjectMapper json,long id,String raw){
    var saved=parse(json,raw);
    db.update("update entries set reader_destinations=? where id=?",
        json.writeValueAsString(new Choices(UUID.randomUUID().toString(),saved.editions)),id);
  }

  static String identity(String label,String url){
    if(url==null)return "";
    var unit=ReadingEvidence.unit("registry:",label,url);
    String evidence=unit==null?url:unit.identity();
    return UUID.nameUUIDFromBytes(evidence.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
  }

  private List<Provider> providers(String uid,String language){
    List<Provider> candidates=db.query("""
        select s.source_key, v.config_json, f.releases,
          s.problem is null and f.problem is null and f.checked is not null
        from source_registry s join source_versions v on v.id=s.live_id and v.source_key=s.source_key
        join release_feeds f on f.feed_key=concat('registry:',v.id)
        where s.edition_uid=? and s.state='active' and s.link_url is null and v.tested is not null
          and lower(json_unquote(json_extract(v.config_json,'$.language')))=?
          and (json_unquote(json_extract(v.config_json,'$.method'))='series'
            or json_unquote(json_extract(v.config_json,'$.chapter'))='{link}')
        order by s.priority,s.source_key
        """,(r,i)->{
          // A damaged optional registry entry must not block ordinary title access.
          String key=r.getString(1),config=r.getString(2),releases=r.getString(3);
          boolean healthy=r.getBoolean(4);
          try{
            var mapping=json.readValue(config,SourceMapping.class);
            String name=SourceManager.sampleHost(mapping);
            var urls=new LinkedHashMap<String,String>();
            if(uid.equals(mapping.edition())&&releases!=null){
              var rows=Arrays.asList(json.readValue(releases,Release[].class));
              var unique=SourceManager.measure(rows).links();
              for(var row:rows){
                String link=row.readerUrl();
                if(link==null||link.length()>1600||!unique.contains(row.label()))continue;
                try{
                  var uri=java.net.URI.create(link);
                  if("https".equals(uri.getScheme())&&uri.getUserInfo()==null&&uri.getHost()!=null
                      && (mapping.method().equals("series")?ReadingEvidence.unit("registry:",row.label(),link)!=null:
                          name.equalsIgnoreCase(uri.getHost())))urls.put(row.label(),link);
                }catch(IllegalArgumentException invalid){ /* unavailable */ }
              }
            }
            return new Provider(key,name,healthy,urls);
          }catch(RuntimeException invalid){return null;}
        },uid,language);
    return candidates.stream().filter(Objects::nonNull).toList();
  }

  private Context load(long actor,long id,boolean shared,boolean lock){
    String sql=shared?"""
        select c.edition_uid,c.managed_feed,c.default_destinations,null reader_destinations,0 revision
        from catalogue c where c.id=?
        """:"""
        select c.edition_uid,c.managed_feed,c.default_destinations,e.reader_destinations,e.revision
        from entries e join catalogue c on c.id=e.manga
        where e.id=? and e.owner=? and e.feed_override is null and e.reader_pattern is null and e.source_url is null
        """;
    var rows=db.queryForList(sql+(lock?" for update":""),shared?new Object[]{id}:new Object[]{id,actor});
    if(rows.isEmpty()||rows.getFirst().get("edition_uid")==null)return null;
    var row=rows.getFirst();
    String uid=(String)row.get("edition_uid");
    String language="en";
    if(row.get("managed_feed") instanceof String feed && feed.startsWith("registry:")){
      var languages=db.queryForList("""
          select lower(json_unquote(json_extract(config_json,'$.language'))) from source_versions
          where concat('registry:',id)=?
          """,String.class,feed);
      if(languages.isEmpty())return null;
      language=languages.getFirst();
    }
    return new Context(uid,language,((Number)row.get("revision")).longValue(),
        parse(json,(String)row.get("reader_destinations")),parse(json,(String)row.get("default_destinations")),
        providers(uid,language));
  }

  static List<Decision> resolve(Context c){
    var own=c.pins(false);
    var defaults=c.pins(true);
    if(own.isEmpty()&&defaults.isEmpty())return List.of();
    var labels=new LinkedHashSet<String>();
    for(var p:c.providers)labels.addAll(p.urls.keySet());
    labels.addAll(own.keySet());
    labels.addAll(defaults.keySet());
    labels.remove("");
    var decisions=new ArrayList<Decision>();
    var available=new HashMap<String,Provider>();
    c.providers.forEach(p->available.put(p.key,p));
    for(String label:labels){
      var scope=own.containsKey(label)||own.containsKey("")?own:defaults;
      boolean explicit=scope.containsKey(label);
      var pin=scope.getOrDefault(label,scope.get(""));
      if(pin==null)continue;
      var chosen=available.get(pin.key);
      String url=chosen==null?null:chosen.urls.get(label);
      String expected=explicit?pin.identity:identity(label,url);
      if(chosen!=null&&chosen.healthy&&url!=null&&identity(label,url).equals(expected)){
        decisions.add(new Decision(label,url,null,chosen.key));
        continue;
      }
      // Compare stable IDs, never infer equivalence just from a shared label.
      Decision route=new Decision(label,null,null,pin.key);
      for(var p:c.providers){
        String other=p.urls.get(label);
        if(!p.healthy||other==null||!identity(label,other).equals(expected))continue;
        route=new Decision(label,explicit?null:other,explicit?other:null,p.key);
        break;
      }
      decisions.add(route);
    }
    return decisions;
  }

  private Panel panel(Context c,boolean shared){
    if(c==null)return null;
    var pins=new LinkedHashMap<String,String>();
    c.pins(shared).forEach((label,pin)->pins.put(label,pin.key));
    var options=c.providers.stream().filter(p->p.healthy&&!p.urls.isEmpty())
        .map(p->new Option(p.key,p.name,List.copyOf(p.urls.keySet()))).toList();
    return new Panel(c.uid,c.language,c.token(shared),c.revision,options,pins,shared?List.of():resolve(c));
  }

  public void applyUpdates(long owner,List<Map<String,Object>> rows){
    var seen=new HashMap<Long,Panel>();
    for(var row:rows){
      if(((Number)row.remove("has_selection")).intValue()==0)continue;
      long entry=((Number)row.get("id")).longValue();
      var panel=seen.computeIfAbsent(entry,id->personal(owner,id));
      if(panel==null)continue;
      String label=Objects.toString(row.get("after_total"),"");
      for(var d:panel.decisions)if(d.label.equals(label)){
        row.put("chapter_url",d.url);
        break;
      }
    }
  }

  Panel personal(long actor,long id){return panel(load(actor,id,false,false),false);}
  Panel shared(long id){return panel(load(0,id,true,false),true);}

  @Transactional
  public void save(long actor,long id,boolean shared,Map<String,String> input){
    if(shared)check("yes".equals(input.get("confirm"))&&Boolean.TRUE.equals(db.queryForObject(
        "select exists(select 1 from accounts where id=? and role='ADMIN' and not banned)",Boolean.class,actor)),
        "Confirm the shared source change.");
    Context c=load(actor,id,shared,true);
    check(c!=null&&c.uid.equals(input.get("edition"))&&c.language.equals(input.get("language"))
        &&c.token(shared).equals(input.get("stamp"))&&Long.toString(c.revision).equals(input.get("revision")),
        "Sources changed. Reload this edition.");
    String key=input.get("key"),label=input.get("label");
    check(key!=null&&label!=null&&label.length()<=100,"Choose a source and chapter.");
    var pins=new LinkedHashMap<>(c.pins(shared));
    if(key.isEmpty())pins.remove(label);
    else{
      var p=c.providers.stream().filter(v->v.key.equals(key)&&v.healthy&&!v.urls.isEmpty()).findFirst()
          .orElseThrow(()->new IllegalArgumentException("Source unavailable."));
      check(label.isEmpty()||p.urls.containsKey(label),"No unique link for this chapter.");
      pins.put(label,new Pin(key,label.isEmpty()?"":identity(label,p.urls.get(label))));
    }
    var groups=new LinkedHashMap<>((shared?c.defaults:c.mine).editions);
    if(pins.isEmpty())groups.remove(c.scope());else groups.put(c.scope(),pins);
    String raw=json.writeValueAsString(new Choices(UUID.randomUUID().toString(),groups));
    parse(json,raw);
    if(shared){
      db.update("update catalogue set default_destinations=? where id=?",raw,id);
      db.update("insert into moderation_log(actor,action,subject) values(?,'Reading source',?)",actor,
          id+" "+c.language+" "+(label.isEmpty()?"title":"chapter")+" "+(key.isEmpty()?"automatic":key));
    }else db.update("update entries set reader_destinations=? where owner=? and id=?",raw,actor,id);
  }
}

@RestController
@RequiredArgsConstructor
class DestinationApi {
  final Owner owner;
  final Destinations service;

  @GetMapping("/api/admin/sources/{id}/destinations")
  Object sharedDestinations(@PathVariable long id){return service.shared(id);}

  @PutMapping("/api/admin/sources/{id}/destinations")
  Object saveSharedDestination(@PathVariable long id,@RequestBody Map<String,String> input){
    service.save(owner.id(),id,true,input);
    return service.shared(id);
  }

  @PutMapping("/api/library/{id}/destinations")
  Object saveDestination(@PathVariable long id,@RequestBody Map<String,String> input){
    service.save(owner.id(),id,false,input);
    return service.personal(owner.id(),id);
  }
}
