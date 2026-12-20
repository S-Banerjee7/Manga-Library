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

/** A fixed destination, anonymous low-volume reads, no cover downloads or redirects. */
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
  static Comic parse(JsonNode node) {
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
    return new Comic(BASE+Long.parseLong(key),name,String.join(", ",names),kind,"","","","",
        a.path("synopsis").asString("").replaceAll("<[^>]{1,500}>",""),"","https://kitsu.app/manga/"+key,
        date.matches("[0-9]{4}-.*")?Integer.valueOf(date.substring(0,4)):null,
        state.equals("current")?"ongoing":state,null,chapters>0?chapters:null,null);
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
      var req=HttpRequest.newBuilder(URI.create(API+path)).timeout(Duration.ofSeconds(8))
          .header("Accept","application/vnd.api+json").header("User-Agent","Glypharyn/1 personal tracker").build();
      var res=http.send(req,HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(),2_000_000));
      if(res.statusCode()==429)next=System.currentTimeMillis()+120000;
      if(res.statusCode()!=200)throw new IllegalStateException();
      var data=json.readTree(res.body()).path("data");
      if(!data.isArray())return List.of(Objects.requireNonNull(parse(data)));
      List<Comic> out=new ArrayList<>();
      for(var item:data){Comic c=parse(item);if(c!=null)out.add(c);}
      return List.copyOf(out);
    }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException();}
    catch(java.io.IOException e){throw new IllegalStateException();}
  }
}
