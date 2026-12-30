package com.mangavault.metadata;

import com.mangavault.metadata.ReleaseClient.Release;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** A fixed set of fields and selectors. No expression evaluator or linked-resource fetching. */
record SourceMapping(String key,String method,String edition,String format,String language,String remote,
    String endpoint,String chapter,String rows,String label,String title,String synopsis,String identity,String permission,
    int pages,int hours,int priority,boolean bearer) {

  static void check(boolean ok,String message){
    if(!ok) throw new IllegalArgumentException(message);
  }
  String expand(String template,int page,String value) {
    return template.replace("{id}",remote).replace("{page}",Integer.toString(page))
        .replace("{chapter}",URLEncoder.encode(value,StandardCharsets.UTF_8).replace("+","%20"));
  }
  boolean manual(){return "link".equals(method);}
  void validate(){
    check(key.matches("[a-z][a-z0-9_]{1,31}") && remote.matches("[a-zA-Z0-9_-]{1,80}"),"Check the source and series identifiers.");
    check(Set.of("link","json","xml","rss","atom","html","series").contains(method),"Choose a source method.");
    check(language.matches("[a-z]{2,3}(-[A-Za-z]{2,4})?") && edition.equals(UUID.fromString(edition).toString()),
        "Use an edition UUID and language code.");
    check(Set.of("manga","manhwa","manhua","novel").contains(format),"Choose a format.");
    check(hours>=6 && hours<=168 && pages>=1 && pages<=3 && priority>=1 && priority<=100,"Check schedule, priority and page count.");
    check(pages==1 || endpoint.contains("{page}"),"Add {page} to use more than one page.");
    check(permission.length()<=500 && !endpoint.contains("{chapter}") && !endpoint.contains("@"),"Check the endpoint and permission note.");
    var address=SourceTransport.address(expand(endpoint,1,""));
    check(!endpoint.substring(0,endpoint.indexOf('/',8)<0?endpoint.length():endpoint.indexOf('/',8)).contains("{"),
        "Keep the host fixed.");
    if(method.equals("series")){
      check(!ReadingSources.series(endpoint).isEmpty() && pages==1 && !bearer && chapter.isBlank(),
          "Use a supported public series URL without credentials.");
      return;
    }
    if(!chapter.isBlank() && !chapter.equals("{link}")) {
      check(chapter.contains("{chapter}") && SourceTransport.address(expand(chapter,1,"12.5a")).getHost().equals(address.getHost()),
          "Use a same-host chapter template with {chapter}.");
    }
    if(manual()) {check(!chapter.equals("{link}"),"Choose a feed before mapping its links.");return;}
    check(!rows.isBlank() && !label.isBlank() && (!identity.isBlank() || endpoint.contains("{id}")),
        "Specify a series identifier in the endpoint or map it from each row.");
    for(String field:List.of(rows,label,title,synopsis,identity)) if(!field.isEmpty()){
      check(field.length()<=80 && (method.equals("json")?field.matches("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+){0,5}"):
          field.matches("[.#]?[A-Za-z_][A-Za-z0-9_-]*( [.#]?[A-Za-z_][A-Za-z0-9_-]*){0,2}")),
          "Use simple selectors or dotted JSON keys.");
    }
  }

  static JsonNode at(JsonNode node,String path) {
    for(String part:path.split("\\.")) node=node.path(part);
    return node;
  }
  static String text(Element node,String selector){
    if(selector.isBlank())return "";
    var child=node.select(selector);
    check(child.size()<=1,"Multiple values for one field.");
    return child.isEmpty()?"":child.first().text().strip();
  }
  Release row(String raw,String name,String id) {
    check(identity.isEmpty() || remote.equals(id),"Series identifier mismatch. Review the edition.");
    String value=raw.strip();
    if(method.equals("rss") || method.equals("atom"))
      value=value.replaceFirst("(?i)^.*?\\b(?:chapter|ch\\.?)\\s+(?=\\d)","");
    check(!value.isBlank() && value.length()<=100 && name.length()<=240 && !value.contains("\0"),
        "Invalid or missing chapter label.");
    return new Release(value,null,name,chapter.isBlank()?null:expand(chapter,1,value));
  }
  Release linked(Release row,String raw) {
    if(!chapter.equals("{link}"))return row;
    if(raw.isBlank())return new Release(row.label(),null,row.title(),null);
    var url=SourceTransport.address(raw.strip());
    check(url.getHost().equals(SourceTransport.address(expand(endpoint,1,"")).getHost()),
        "Chapter links must use the approved series host.");
    return new Release(row.label(),null,row.title(),url.toString());
  }
  String summary(ObjectMapper mapper,String data) {
    if(manual() || synopsis.isEmpty())return "";
    String value=method.equals("json")?at(mapper.readTree(data),synopsis).asString(""):
        text(Jsoup.parse(data,"",method.equals("html")?Parser.htmlParser():Parser.xmlParser()),synopsis);
    check(!value.isBlank() && value.length()<=4000 && !value.contains("\0"),"Check the mapped series synopsis.");
    return value.strip();
  }
  List<Release> parse(ObjectMapper mapper,String data) {
    check(data!=null && data.length()<=SourceTransport.MAX,"Check sample size.");
    if(manual())return List.of(rowLink("12.5a"),rowLink("Prologue"));
    if(method.equals("series"))return List.of();
    var list=new ArrayList<Release>();
    if(method.equals("json")){
      var array=at(mapper.readTree(data),rows);
      check(array.isArray() && array.size()<=150,"Expected an array of at most 150 releases.");
      for(var item:array) list.add(linked(row(at(item,label).asString(""),title.isBlank()?"":at(item,title).asString(""),
          identity.isBlank()?"":at(item,identity).asString("")),item.path("link").asString("")));
    } else {
      if(!method.equals("html"))check(!data.toLowerCase(Locale.ROOT).contains("<!doctype")
          && !data.toLowerCase(Locale.ROOT).contains("<!entity"),"XML declarations with external resources are unsupported.");
      var doc=Jsoup.parse(data,"",method.equals("html")?Parser.htmlParser():Parser.xmlParser());
      var items=doc.select(rows);
      check(items.size()<=150,"Limit the page to 150 releases.");
      for(var item:items) {
        var ref=item.selectFirst(method.equals("html")?"a[href]":"link");
        list.add(linked(row(text(item,label),text(item,title),text(item,identity)),ref==null?"":ref.hasAttr("href")?ref.attr("href"):ref.text()));
      }
    }
    check(!list.isEmpty(),"No matching releases. Check the mapping.");
    var seen=new HashMap<String,String>();
    for(var row:list)if(row.readerUrl()!=null){
      var old=seen.putIfAbsent(row.label(),row.readerUrl());
      check(old==null || old.equals(row.readerUrl()),"Conflicting destinations for one label.");
    }
    return Releases.sorted(list);
  }
  private Release rowLink(String label){
    return new Release(label,null,"Link preview",expand(chapter.isBlank()?endpoint:chapter,1,label));
  }
}
