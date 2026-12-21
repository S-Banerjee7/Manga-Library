package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import com.mangavault.metadata.MetadataProvider.Comic;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.*;

/** A fixed destination, anonymous low-volume reads, allowlisted cover references and no redirects. */
@Component
class Kitsu {
  // Legacy numeric routes need a collision-free, JS-safe key. UUIDs identify editions externally.
  static final long BASE = 8_000_000_000_000_000L;
  static final String API = "https://kitsu.app/api/edge/manga";
  private final ObjectMapper json = new ObjectMapper();
  private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
  private final Cache<String,List<Comic>> cache=Caffeine.newBuilder().maximumSize(100)
      .expireAfterWrite(Duration.ofMinutes(40)).build();
  private long next;
  static Comic parse(JsonNode node) { return parse(node,Map.of()); }

  static Comic parse(JsonNode node, Map<String,String> categories) {
    String key=node.path("id").asString("");
    var a=node.path("attributes");
    String name=a.path("canonicalTitle").asString("").strip();
    String kind=a.path("subtype").asString("").toLowerCase(Locale.ROOT);
    if(!key.matches("[1-9][0-9]{0,8}") || !node.path("type").asString("").equals("manga")
        || !Set.of("novel","manhwa","manhua","manga","oel").contains(kind)
        || name.isEmpty() || name.length()>500 || a.path("nsfw").asBoolean(false)
        || "R18".equals(a.path("ageRating").asString("")))return null;
    var names=new LinkedHashSet<String>();
    for(String field:List.of("titles","abbreviatedTitles")) for(var n:a.path(field)){
      var title=n.asString("").strip();
      if(!title.isEmpty()&&title.length()<=500&&names.size()<24)names.add(title);
    }
    names.remove(name);
    String date=a.path("startDate").asString("");
    int chapters=a.path("chapterCount").asInt(0);
    String state=a.path("status").asString("");
    var tags = new LinkedHashSet<String>();
    for (var ref:node.path("relationships").path("categories").path("data")) {
      String tag = categories.get(ref.path("id").asString(""));
      if (tag != null && tags.size() < 16) tags.add(tag);
    }
    String cover = "";
    for (String size:List.of("medium","large","small","original")) {
      String candidate=a.path("posterImage").path(size).asString("");
      if (Covers.kitsu(candidate) && candidate.contains("/"+key+"/")) { cover=candidate; break; }
    }
    String summary=a.path("synopsis").asString("");
    if (summary.isBlank()) summary=a.path("description").asString("");
    String raw=a.path("averageRating").asString("");
    Double rating=raw.matches("[0-9]{1,3}([.][0-9]{1,4})?") ? Double.valueOf(raw) : null;
    if (rating!=null && rating>100) rating=null;
    return new Comic(BASE+Long.parseLong(key),name,String.join(", ",names),kind,"",String.join(", ",tags),"","",
        summary.replaceAll("<[^>]{1,500}>",""),cover,"https://kitsu.app/manga/"+key,
        date.matches("[0-9]{4}-.*")?Integer.valueOf(date.substring(0,4)):null,
        state.equals("current")?"ongoing":state.equals("finished")?"completed":state,rating,chapters>0?chapters:null,null);
  }
  List<Comic> search(String q) {
    if(q.isBlank()||q.length()>500)return List.of();
    return read("?filter%5Btext%5D="+URLEncoder.encode(q,StandardCharsets.UTF_8)+"&page%5Blimit%5D=15");
  }
  List<Comic> popular(){return read("?sort=-userCount&page%5Blimit%5D=20");}
  Comic get(long id){
    var c=read("/"+(id-BASE)).getFirst();
    if(c.id()!=id)throw new IllegalStateException();
    return c;
  }
  private List<Comic> read(String path){
    MangaBaka.requireSource("KITSU");
    return cache.get(path,this::fetch);
  }
  private synchronized List<Comic> fetch(String path){
    long now=System.currentTimeMillis();
    if(now<next)throw new IllegalStateException("Wait before retrying Kitsu.");
    next=now+2000;
    try{
      MangaBaka.recordFetch("Kitsu");
      var req=HttpRequest.newBuilder(URI.create(API+path+(path.contains("?")?"&":"?")+"include=categories")).timeout(Duration.ofSeconds(8))
          .header("Accept","application/vnd.api+json").header("User-Agent","Glypharyn/1 personal tracker").build();
      var res=http.send(req,HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(),2_000_000));
      if(res.statusCode()==429)next=System.currentTimeMillis()+120000;
      if(res.statusCode()!=200)throw new IllegalStateException();
      var document=json.readTree(res.body());
      var categories = new HashMap<String,String>();
      for (var item:document.path("included")) {
        var a=item.path("attributes");
        String tag=a.path("title").asString("").strip();
        if ("categories".equals(item.path("type").asString("")) && !a.path("nsfw").asBoolean(false)
            && !tag.isBlank() && tag.length()<=60 && !tag.contains(","))
          categories.put(item.path("id").asString(""),tag);
      }
      var data=document.path("data");
      if(!data.isArray())return List.of(Objects.requireNonNull(parse(data,categories)));
      List<Comic> out=new ArrayList<>();
      for(var item:data){Comic c=parse(item,categories);if(c!=null)out.add(c);}
      return List.copyOf(out);
    }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException();}
    catch(java.io.IOException e){throw new IllegalStateException();}
  }
}
