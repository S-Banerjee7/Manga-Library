package com.mangavault.metadata;

import com.mangavault.telegram.TelegramBot;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LilySources {
  final ChapterReaders readers;
  final Releases releases;
  final MetadataProvider provider;
  final ReleaseClient client;
  final Discovery discovery;
  final com.mangavault.recommendation.RecommendationProvider ranking;
  final org.springframework.jdbc.core.JdbcTemplate db;

  static Map<String,String> tap(String text,String cmd){return Map.of("text",text,"callback_data",cmd);}
  public boolean onlineChart(String command,String arg){
    return command.equals("/trending")&&provider.enabled()&&arg.matches("(manga|manhwa|manhua|novel)( [0-9]{1,3})?");
  }
  public Map<String,Object> browse(long chat,long owner,String command,String arg){
    var rows=new ArrayList<List<Map<String,String>>>();
    boolean local=arg.equals("local")||arg.endsWith(" local");
    if(command.equals("/trending")&&(arg.isBlank()||arg.equals("local"))){
      for(String format:List.of("manga","manhwa","manhua","novel"))
        rows.add(List.of(tap(format.substring(0,1).toUpperCase(Locale.ROOT)+format.substring(1),"/trending "+format+(local?" local":""))));
      rows.add(List.of(tap(local?"Switch to Global":"Switch to Local",local?"/trending":"/trending local")));
      return TelegramBot.buttons(chat,"🔥 Trending · "+(local?"Local":"Global")+"\nChoose a format.",rows);
    }
    if(command.equals("/bookinfo"))return details(chat,arg);
    boolean picks=command.equals("/foryou");
    String[] fields=arg.split(" ");
    String format=picks?"":fields[0];
    String number=picks?arg:fields.length>1?fields[1]:"";
    int page=number.matches("[0-9]{1,3}")?Integer.parseInt(number):0;
    int offset=picks?page*8:(page%3)*8;
    var chart=picks?null:discovery.chartPage(format,1+page/3,local);
    if(picks && !ranking.hasPreferences(owner))return TelegramBot.message(chat,
        "✨ For You\nRate or favorite a story, save a bookmark or record your reading progress to get personal picks.");
    var items=picks?ranking.recommend(owner):chart.rows();
    for(var item:items.stream().skip(offset).limit(8).toList()){
      String title=item.get("title").toString();
      rows.add(List.of(tap(title.substring(0,Math.min(54,title.length())),"/bookinfo "+item.get("id"))));
    }
    var nav=new ArrayList<Map<String,String>>();
    String prefix=picks?"/foryou ":"/trending "+format+" ";
    String suffix=local&&!picks?" local":"";
    if(page>0)nav.add(tap("← Previous",prefix+(page-1)+suffix));
    if(items.size()>offset+8&&page<999)nav.add(tap("Next →",prefix+(page+1)+suffix));
    if(!nav.isEmpty())rows.add(nav);
    if(!picks)rows.add(List.of(tap("Format","/trending"+suffix),
        tap(local?"Switch to Global":"Switch to Local","/trending "+format+(local?"":" local"))));
    String title=picks?"✨ For You":"🔥 Trending · "+(local?"Local":"Global")+" · "+format;
    return TelegramBot.buttons(chat,title+" · Page "+(page+1)+
        (offset>=items.size()?"\nNo picks here yet.":"\nChoose a title for details."),rows);
  }

  Map<String,Object> details(long chat,String key){
    Map<String,Object> book;
    String url,cover,chapter="Unavailable",score="Unavailable";
    if(key.matches("dex:[a-f0-9-]{36}")&&provider.enabled()){
      book=client.metadata(key);
      url="https://mangadex.org/title/"+key.substring(4);
      cover=Objects.toString(book.get("externalCover"),"");
      try{chapter=Objects.toString(Releases.highest(Releases.sorted(client.page(key,1).items())),"Unavailable");}catch(RuntimeException ignored){}
      try{score=client.dexRating(key.substring(4));}catch(RuntimeException ignored){}
    }else if(key.matches("-?[0-9]{1,19}")){
      book=db.queryForMap("select title,summary,url,cover,community,total,mu_id from catalogue c where id=? and not exists(select 1 from discovery_bans b where b.manga=c.id)",Long.parseLong(key));
      url=Objects.toString(book.get("url"),"");
      cover=Objects.toString(book.get("cover"),"");
      if(book.get("community")!=null)score=book.get("community")+"/100";
      if(book.get("mu_id")!=null)chapter=Objects.toString(Releases.highest(Releases.sorted(releases.read("mu:"+book.get("mu_id")))),chapter);
      if(chapter.equals("Unavailable")&&book.get("total")!=null)chapter=book.get("total")+" listed";
    }else return TelegramBot.message(chat,"Choose a title from the results.");
    String summary=Objects.toString(book.get("summary"),"").strip();
    String title=Objects.toString(book.get("title"),"").strip();
    String text="📖 "+title.substring(0,Math.min(160,title.length()))+"\nLatest chapter · "+chapter+"\n★ Community · "+score+"\n\n"+
        (summary.isEmpty()?"No synopsis yet.":summary.length()>580?summary.substring(0,580)+"…":summary);
    var rows=new ArrayList<List<Map<String,String>>>();
    if(url.startsWith("https://mangadex.org/")||url.startsWith("https://mangabaka.org/")||url.startsWith("https://www.mangaupdates.com/"))
      rows.add(List.of(link("Open series ↗",url)));
    var result=TelegramBot.buttons(chat,text,rows);
    if(cover.startsWith("https://uploads.mangadex.org/")||cover.startsWith("https://cdn.mangabaka.org/")||cover.startsWith("https://cdn.mangaupdates.com/")){
      result.put("link_preview_options",Map.of("url",cover,"prefer_large_media",true,"show_above_text",true));
      rows.add(List.of(link("View cover",cover)));
      result.put("reply_markup",Map.of("inline_keyboard",rows));
    }
    return result;
  }

  static Map<String,String> link(String label,String url) {return Map.of("text",label,"url",url);}

  public List<List<Map<String,String>>> links(Map<String,Object> entry,String label,boolean supplement) {
    var choice=releases.decision(entry,label);
    if(choice!=null){
      var routed=new ArrayList<List<Map<String,String>>>();
      if(choice.url()!=null)routed.add(List.of(link("📖 "+label+" · "+java.net.URI.create(choice.url()).getHost(),choice.url())));
      else if(choice.ask()!=null)routed.add(List.of(link("Use "+java.net.URI.create(choice.ask()).getHost()+" once?",choice.ask())));
      return routed;
    }
    var found=new LinkedHashSet<String>();
    for(var row:releases.read((String)entry.get("feed")))
      if(label.equals(row.label()) && row.readerUrl()!=null) found.add(row.readerUrl());
    if(entry.get("reader_pattern") instanceof String pattern && label.matches("[0-9]{1,18}(?:[.][0-9]{1,12})?[a-zA-Z]?"))
      found.add(pattern.replace("{chapter}",label));
    if(supplement) try {
      for(int page=1;page<=3;page++){
        var links=readers.links(entry,page);
        if(links.conflicts().contains(label))break;
        for(var row:links.items()) if(label.equals(row.label())) found.add(row.readerUrl());
        if(!found.isEmpty() || !links.more()) break;
      }
    } catch(RuntimeException ignored) { }
    var rows=new ArrayList<List<Map<String,String>>>();
    for(String url:found) {
      if(url==null || !url.startsWith("https://") || url.length()>1600) continue;
      try {
        String host=java.net.URI.create(url).getHost();
        if(host!=null) rows.add(List.of(link("📖 "+label+" · "+host,url)));
      } catch(IllegalArgumentException ignored) { }
      if(rows.size()==4) break;
    }
    return rows;
  }

  public Map<String,Object> chapter(long chat,Map<String,Object> entry,String label,String site) {
    var rows=links(entry,label,true);
    String note=rows.isEmpty()?"No direct link found. Check the series or edit your source.":"Open on the site below. Your saved place won’t change.";
    rows.add(List.of(link("Title & source settings",site+"/title/"+entry.get("id"))));
    return TelegramBot.buttons(chat,"📚 "+Objects.toString(entry.get("canonical"),(String)entry.get("title"))
        +" · Chapter "+label+"\n"+note,rows);
  }
}
