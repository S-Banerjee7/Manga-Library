package com.mangavault.metadata;

import com.mangavault.telegram.TelegramBot;
import java.util.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LilySources {
  final ChapterReaders readers;
  final Releases releases;

  public Map<String,Object> find(long chat,String query) {
    String q=URLEncoder.encode(query.substring(0,Math.min(180,query.length())),StandardCharsets.UTF_8);
    var rows=new ArrayList<List<Map<String,String>>>();
    rows.add(List.of(link("MangaDex","https://mangadex.org/titles?q="+q),
        link("WEBTOON","https://www.webtoons.com/en/search?keyword="+q)));
    rows.add(List.of(link("NovelUpdates","https://www.novelupdates.com/?s="+q+"&post_type=seriesplans"),
        link("MangaUpdates","https://www.mangaupdates.com/series?search="+q)));
    return TelegramBot.buttons(chat,"🔎 Where would you like to look? The site receives your search when you open it.",rows);
  }

  static Map<String,String> link(String label,String url) {return Map.of("text",label,"url",url);}

  public List<List<Map<String,String>>> links(Map<String,Object> entry,String label,boolean supplement) {
    var found=new LinkedHashSet<String>();
    for(var row:releases.read((String)entry.get("feed")))
      if(label.equals(row.label()) && row.readerUrl()!=null) found.add(row.readerUrl());
    if(entry.get("reader_pattern") instanceof String pattern && label.matches("[0-9]{1,18}(?:[.][0-9]{1,12})?[a-zA-Z]?"))
      found.add(pattern.replace("{chapter}",label));
    if(supplement) try {
      for(var row:readers.links(entry,1).items())
        if(label.equals(row.label())) found.add(row.readerUrl());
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
    String note=rows.isEmpty()?"No direct link found. Check the series or edit your source.":"Choose a reader below.";
    rows.add(List.of(link("Title & source settings",site+"/title/"+entry.get("id"))));
    String mark="/mark "+entry.get("id")+" "+entry.get("revision")+" "+label;
    if(mark.length()<=64) rows.add(List.of(Map.of("text","Review progress","callback_data",mark)));
    return TelegramBot.buttons(chat,"📚 "+Objects.toString(entry.get("canonical"),(String)entry.get("title"))
        +" · Chapter "+label+"\n"+note,rows);
  }
}
