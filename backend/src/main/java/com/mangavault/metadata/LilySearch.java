package com.mangavault.metadata;

import com.github.benmanes.caffeine.cache.*;
import com.mangavault.library.Library;
import com.mangavault.telegram.TelegramBot;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import static com.mangavault.metadata.LilySources.*;

/** Telegram sees only a short search handle and page numbers. No URL comes from a callback. */
@Service
@RequiredArgsConstructor
public class LilySearch {
  final Library library;
  final Releases releases;
  final MetadataProvider provider;
  final ReleaseClient client;
  private record Query(long owner,long chat,String term,boolean catalog){}
  private record Series(String title,String key){}
  private final Cache<String,Query> searches=Caffeine.newBuilder().maximumSize(200)
      .expireAfterWrite(Duration.ofMinutes(10)).build();
  private final Cache<String,List<Series>> results=Caffeine.newBuilder().maximumSize(200)
      .expireAfterWrite(Duration.ofMinutes(15)).build();
  private final Cache<String,ReleaseClient.Page> pages=Caffeine.newBuilder().maximumSize(60)
      .expireAfterWrite(Duration.ofMinutes(10)).build();

  static String shortName(String value){
    return value.codePointCount(0,value.length())<=55?value:value.substring(0,value.offsetByCodePoints(0,54))+"…";
  }
  private static String encoded(String term){
    return URLEncoder.encode(term,StandardCharsets.UTF_8).replace("+","%20");
  }
  public Map<String,Object> begin(long owner,long chat,String term,boolean catalog,boolean dex){
    if(term.contains("://") && (catalog || ReadingSources.series(term).isEmpty()))
      return TelegramBot.message(chat,"Use a MangaDex, WEBTOON or MADNovels series URL, or search by title.");
    if(term.isBlank() || term.length()>(!catalog && term.startsWith("https://")?900:160))
      return TelegramBot.message(chat,"Try "+(catalog?"/catalog":"/find")+" Garden with a title up to 160 characters.");
    String id=UUID.randomUUID().toString().substring(0,18);
    Query query=new Query(owner,chat,term,catalog);
    searches.put(id,query);
    return dex?open(owner,chat,id+" dex 0"):choices(query,id);
  }

  private Map<String,Object> choices(Query q,String id){
    var rows=new ArrayList<List<Map<String,String>>>();
    String cmd="/lookup "+id+" ";
    if(q.catalog){
      if(provider.enabled() && MangaBaka.allowed("mb"))rows.add(List.of(tap("MangaBaka",cmd+"mb 0")));
      if(provider.enabled() && MangaBaka.allowed("mu"))rows.add(List.of(tap("MangaUpdates",cmd+"mu 0")));
      rows.add(List.of(link("NovelUpdates · website ↗","https://www.novelupdates.com/?s="+encoded(q.term)+"&post_type=seriesplans")));
    }else{
      String key=ReadingSources.series(q.term);
      if(!key.isEmpty()){
        String site=key.split(":")[0];
        if(provider.enabled() && MangaBaka.allowed(site))rows.add(List.of(tap(ReadingSources.directory.get(site).name()+" · Chapters",cmd+"url 0 0")));
        return TelegramBot.buttons(q.chat,rows.isEmpty()?"This site is disabled. Try a title search.":"Browse this series without adding it to your library.",rows);
      }
      for(String site:List.of("dex","ws"))
        if(provider.enabled() && MangaBaka.allowed(site))rows.add(List.of(tap(ReadingSources.directory.get(site).name()+
            (site.equals("ws")?" · English books":" · English"),cmd+site+" 0")));
      if(!releases.shared(q.term).isEmpty())rows.add(List.of(tap("Shared chapter lists",cmd+"shared 0")));
      for(var e:library.list(q.owner,Map.of("name",q.term,"size","8","sort","Title")).rows()){
        String feed=Objects.toString(e.get("feed"),"");
        String name=switch(feed.split(":",2)[0]){
          case "wt" -> "WEBTOON";
          case "mad" -> "MADNovels";
          case "dex" -> "MangaDex";
          default -> "Saved links";
        };
        if(ChapterReaders.apply(releases.read(feed),(String)e.get("reader_pattern")).stream().anyMatch(r->r.readerUrl()!=null))
          rows.add(List.of(tap(shortName(name+" · "+e.get("title")),cmd+"saved "+e.get("id")+" 0")));
      }
    }
    String note=q.catalog?"Choose a tracking catalogue for series details.":"Choose a site or a saved list. You can also use /find with a supported series URL.";
    return TelegramBot.buttons(q.chat,"🔎 "+q.term+"\n"+note+"\nOnly a site you choose receives your search."+
        (rows.isEmpty()?"\nNo sources available. Add chapter links in your library.":""),rows);
  }

  private List<Series> search(Query q,String kind){
    var out=new ArrayList<Series>();
    if(kind.equals("shared")){
      for(var r:releases.shared(q.term))out.add(new Series(r.title(),"registry:"+r.version()));
    }else if(kind.equals("ws")){
      for(String title:ReadingSources.titles(q.term))out.add(new Series(title,"ws:"+title));
    }else if(kind.equals("dex")){
      for(var item:client.searchDex(encoded(q.term)).path("data")){
        String id=item.path("id").asString("");
        var titles=item.path("attributes").path("title");
        String title=titles.path("en").asString("");
        if(title.isBlank())for(var value:titles)if(!value.asString("").isBlank()){title=value.asString("");break;}
        if(ReleaseClient.dexReader(id,"en")!=null && !title.isBlank())out.add(new Series(title,"dex:"+id));
      }
    }else{
      for(var comic:kind.equals("mu")?client.find(q.term):provider.search(q.term)){
        String url=comic.url();
        if(url!=null && url.startsWith(kind.equals("mu")?"https://www.mangaupdates.com/series/":"https://mangabaka.org/"))
          out.add(new Series(comic.title()+" · "+comic.format(),url));
      }
    }
    return List.copyOf(out);
  }

  public Map<String,Object> open(long owner,long chat,String arg){
    boolean jump=arg.endsWith(" j");
    if(jump)arg=arg.substring(0,arg.length()-2);
    String[] a=arg.split(" ",-1);
    Query q=searches.getIfPresent(a[0]);
    if(q==null || q.owner!=owner || q.chat!=chat || a.length<2)
      return TelegramBot.message(chat,"Search expired. Start again with /find or /catalog.");
    String id=a[0], cmd="/lookup "+id+" ", kind=a[1];
    String rest=arg.substring(id.length()+1);
    var rows=new ArrayList<List<Map<String,String>>>();
    var back=tap("← Sources",cmd+"home");
    try{
      if(!q.catalog && rest.matches("saved [0-9]{1,18} [0-9]{1,6}")){
        var entry=library.one(owner,Long.parseLong(a[2]));
        var list=ChapterReaders.apply(releases.read((String)entry.get("feed")),(String)entry.get("reader_pattern"));
        return chapters(jump,chat,entry.get("title").toString(),new ReleaseClient.Page(list,false),
            cmd+"saved "+a[2]+" ",0,Integer.parseInt(a[3]),back);
      }
      if(rest.equals("home"))return choices(q,id);
      String series=ReadingSources.series(q.term);
      if(!q.catalog && !series.isEmpty()){
        String site=series.split(":")[0];
        if(!provider.enabled() || !MangaBaka.allowed(site) || !rest.matches("url [0-9]{1,2} [0-9]{1,2}"))return choices(q,id);
        int batch=Integer.parseInt(a[2]);
        var page=pages.get(series+"/"+batch,k->site.equals("dex")?client.page(series,batch+1):releases.linked(q.term,batch+1));
        return chapters(jump,chat,ReadingSources.directory.get(site).name(),page,cmd+"url ",batch,Integer.parseInt(a[3]),back);
      }
      if(!q.catalog && rest.matches("(book|wsbook|sharedbook) [0-9]{1,2} [0-9]{1,2} [0-9]{1,2}")){
        String source=kind.equals("book")?"dex":kind.replace("book","");
        int i=Integer.parseInt(a[2]), batch=Integer.parseInt(a[3]);
        var matches=results.getIfPresent(id+source);
        if(matches==null || i>=matches.size())return choices(q,id);
        var item=matches.get(i);
        if(matches.size()>1)back=tap("← Results",cmd+source+" "+(i/8));
        ReleaseClient.Page page;
        if(source.equals("shared")){
          if(releases.shared(q.term).stream().noneMatch(r->item.key.equals("registry:"+r.version())))return choices(q,id);
          page=new ReleaseClient.Page(releases.read(item.key),false);
        }else{
          if(!provider.enabled() || !MangaBaka.allowed(source))return choices(q,id);
          page=pages.get(item.key+"/"+batch,k->source.equals("ws")?ReadingSources.chapters(item.title):client.page(item.key,batch+1));
        }
        return chapters(jump,chat,item.title,page,cmd+kind+" "+i+" ",batch,Integer.parseInt(a[4]),back);
      }
      if(!rest.matches(q.catalog?"(mu|mb) [0-9]":"(dex|ws|shared) [0-9]"))return choices(q,id);
      if(!kind.equals("shared") && (!provider.enabled() || !MangaBaka.allowed(kind)))return choices(q,id);
      String pick=kind.equals("dex")?"book":kind+"book";
      int p=Integer.parseInt(a[2]);
      var matches=results.get(id+kind,k->search(q,kind));
      if(!q.catalog && !kind.equals("ws") && matches.size()==1 && p==0)
        return open(owner,chat,id+" "+pick+" 0 0 0");
      for(int i=p*8;i<Math.min(matches.size(),p*8+8);i++){
        var item=matches.get(i);
        rows.add(List.of(q.catalog?link(shortName(item.title),item.key):tap(shortName(item.title),cmd+pick+" "+i+" 0 0")));
      }
      navigation(rows,p>0?cmd+kind+" "+(p-1):null,matches.size()>8*(p+1)?cmd+kind+" "+(p+1):null);
      rows.add(List.of(back));
      return TelegramBot.buttons(chat,"🔎 "+q.term+"\n"+(matches.isEmpty()?"No matches. Try a shorter title.":
          q.catalog?"Choose a series for its catalogue page.":"Choose a work to check for available chapters."),rows);
    }catch(RuntimeException unavailable){
      return TelegramBot.buttons(chat,"Couldn’t load this list. Try again or choose another source.",
          List.of(List.of(tap("Retry","/lookup "+arg),back)));
    }
  }

  private static void navigation(List<List<Map<String,String>>> rows,String prev,String next){
    var nav=new ArrayList<Map<String,String>>();
    if(prev!=null)nav.add(tap("← Previous",prev));
    if(next!=null)nav.add(tap("Next →",next));
    if(!nav.isEmpty())rows.add(nav);
  }

  private static Map<String,Object> chapters(boolean jump,long chat,String title,ReleaseClient.Page page,
      String cmd,int batch,int index,Map<String,String> back){
    var available=page.items().stream().filter(r->{
      try{return ReleaseClient.url(r.readerUrl())!=null;}catch(IllegalArgumentException invalid){return false;}
    }).toList();
    var destinations=new HashMap<String,String>();
    for(var item:available)destinations.merge(item.label(),item.readerUrl(),(left,right)->left.equals(right)?left:"");
    var items=Releases.sorted(available.stream().filter(r->!destinations.get(r.label()).isEmpty()).toList());
    var rows=new ArrayList<List<Map<String,String>>>();
    boolean saved=cmd.contains(" saved ");
    String prefix=saved?cmd:cmd+batch+" ";
    int p=Math.min(index,Math.max(0,(items.size()-1)/8));
    int count=(items.size()+7)/8;
    if(jump&&count>1){
      int start=(p/8)*8;
      for(int i=start;i<Math.min(count,start+8);i++){
        String first=items.get(i*8).label(),last=items.get(Math.min(items.size()-1,i*8+7)).label();
        rows.add(List.of(tap(shortName(first.equals(last)?first:first+" – "+last),prefix+i)));
      }
      navigation(rows,start>0?prefix+(start-8)+" j":null,start+8<count?prefix+(start+8)+" j":null);
      rows.add(List.of(tap("Back",prefix+p),back));
      return TelegramBot.buttons(chat,"📖 "+shortName(title)+"\nChoose a range from the loaded chapters.",rows);
    }
    for(var r:items.stream().skip(p*8L).limit(8).toList())
      rows.add(List.of(link(shortName((cmd.contains(" wsbook ")?"":"Chapter ")+r.label()+" ↗"),r.readerUrl())));
    navigation(rows,p>0?prefix+(p-1):batch>0?cmd+(batch-1)+" 99":null,
        items.size()>(p+1)*8?prefix+(p+1):page.more()&&batch<99?cmd+(batch+1)+" 0":null);
    if(count>1)rows.add(List.of(tap("Jump to chapter",prefix+p+" j")));
    rows.add(List.of(back));
    return TelegramBot.buttons(chat,"📖 "+shortName(title)+"\n"+(items.isEmpty()?"No linked chapters on this page.":
        "Open a chapter on its site. Use /read when you finish."),rows);
  }
}
