package com.mangavault.metadata;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Capabilities are deliberately separate from permission to contact a site. */
final class ReadingSources {
  record Descriptor(String name,String access){}
  static final Map<String,Descriptor> directory=Map.of(
      "dex",new Descriptor("MangaDex","Title search and English chapters"),
      "ws",new Descriptor("Wikisource","English works with chapter subpages"),
      "wt",new Descriptor("WEBTOON","Series URL and episode list"),
      "mad",new Descriptor("MADNovels","Series URL and recent releases"),
      "nu",new Descriptor("NovelUpdates","Series metadata only"),
      "mu",new Descriptor("MangaUpdates","Catalogue and releases"),
      "mb",new Descriptor("MangaBaka","Catalogue only"));
  static String series(String value){
    if(value==null || !value.startsWith("https://"))return "";
    try{
      String key=ReleaseClient.identify(value);
      if(key==null)return "";
      var location=URI.create(value);
      if(location.getRawFragment()!=null || location.getRawQuery()!=null &&
          !("wt".equals(key.split(":")[0]) && location.getRawQuery().matches("title_no=[0-9]{1,12}")))return "";
      if(Set.of("wt","mad","dex").contains(key.split(":")[0]))return key;
    }catch(IllegalArgumentException ignored){}
    return "";
  }
  static String encode(String value){return URLEncoder.encode(value,StandardCharsets.UTF_8).replace("+","%20");}

  private static class Client {
    static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
        .followRedirects(HttpClient.Redirect.NEVER).build();
  }
  private static long next;
  static synchronized JsonNode wiki(String params){
    MangaBaka.requireSource("ws");
    if(System.currentTimeMillis()<next)throw new IllegalStateException();
    next=System.currentTimeMillis()+1000;
    var request=HttpRequest.newBuilder(URI.create("https://en.wikisource.org/w/api.php?action=query&format=json&formatversion=2&"+params))
        .timeout(Duration.ofSeconds(6)).header("User-Agent","Glypharyn/1.0 (https://github.com/S-Banerjee7/Manga-Library)").build();
    try{
      var response=Client.HTTP.send(request,HttpResponse.BodyHandlers.ofInputStream());
      try(var in=response.body()){
        if(response.statusCode()!=200)throw new IllegalStateException();
        byte[] bytes=in.readNBytes(262145);
        if(bytes.length>262144)throw new IllegalStateException();
        var query=new ObjectMapper().readTree(bytes).path("query");
        if(!query.isObject())throw new IllegalStateException();
        return query;
      }
    }catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IllegalStateException();}
    catch(java.io.IOException ex){throw new IllegalStateException();}
  }
  static List<String> titles(String value){
    var result=new ArrayList<String>();
    for(var hit:wiki("list=prefixsearch&psnamespace=0&pslimit=20&pssearch="+encode(value)).path("prefixsearch")){
      var title=hit.path("title").asString("");
      if(hit.path("ns").asInt(-1)==0 && !title.contains("/") && !title.isBlank())result.add(title);
    }
    return result;
  }
  static ReleaseClient.Page chapters(String title){
    return parts(title,wiki("list=allpages&apnamespace=0&apfilterredir=nonredirects&aplimit=500&apprefix="+encode(title+"/")).path("allpages"));
  }
  static ReleaseClient.Page parts(String title,JsonNode list){
    var out=new ArrayList<ReleaseClient.Release>();
    for(var hit:list){
      String name=hit.path("title").asString("");
      if(hit.path("ns").asInt(-1)!=0 || !name.startsWith(title+"/"))continue;
      String part=name.substring(title.length()+1);
      if(!part.matches("(?i)(?:(?:book|volume|part) [^/]{1,25}/)?(?:chapter [^/]{1,70}|prologue|epilogue|[0-9]{1,4})"))continue;
      String url="https://en.wikisource.org/wiki/"+encode(name.replace(' ','_')).replace("%2F","/");
      out.add(new ReleaseClient.Release(part,"",title,url));
    }
    return new ReleaseClient.Page(List.copyOf(out),false);
  }
}
