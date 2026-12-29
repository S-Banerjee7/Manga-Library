package com.mangavault.metadata;

import com.mangavault.metadata.ReleaseClient.Release;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public MangaDex EN identifiers only. A changed destination poisons the label until reviewed. */
@Service
@RequiredArgsConstructor
public class ChapterEvidence {
  final JdbcTemplate db;

  static String source(Map<String,Object> entry){
    if(entry.get("edition_uid")==null || "novel".equals(entry.get("format")))return null;
    if(entry.get("feed") instanceof String key)return key.matches("mu:[a-zA-Z0-9]{1,12}")?key:null;
    return entry.get("manga") instanceof Number n && n.longValue()>0?"mb:"+n:null;
  }

  @Transactional
  public void remember(Map<String,Object> entry,String series,List<Release> items){
    String key=source(entry);
    if(key==null || ReleaseClient.dexReader(series,"en")==null)return;
    var values=new ArrayList<Object[]>();
    for(var row:items){
      String url=row.readerUrl();
      if(url==null || row.label().isBlank() || row.label().length()>100)continue;
      String id=url.substring(url.lastIndexOf('/')+1);
      if(url.equals(ReleaseClient.dexReader(id,"en")))
        values.add(new Object[]{entry.get("edition_uid"),key,series,row.label(),id});
    }
    if(!values.isEmpty())db.batchUpdate("""
        insert into chapter_evidence(edition,source_key,series,label,chapter_id) values(?,?,?,?,?) as n
        on duplicate key update chapter_id=if(chapter_evidence.chapter_id=n.chapter_id,n.chapter_id,null),observed=now()
        """,values);
  }

  public record Stored(String series,List<Release> items,List<String> conflicts){}
  public Stored read(Map<String,Object> entry){
    String key=source(entry);
    if(key==null)return null;
    var series=new HashSet<String>();
    var items=new ArrayList<Release>();
    var conflicts=new ArrayList<String>();
    db.query("""
        select series,label,chapter_id from chapter_evidence where edition=? and source_key=?
        order by series,label limit 10001
        """,(org.springframework.jdbc.core.RowCallbackHandler)r->{
      series.add(r.getString(1));
      String url=ReleaseClient.dexReader(Objects.toString(r.getString(3),""),"en");
      if(url==null)conflicts.add(r.getString(2));
      else items.add(new Release(r.getString(2),"","",url));
    },entry.get("edition_uid"),key);
    if(series.isEmpty())return null;
    if(series.size()!=1 || items.size()+conflicts.size()>10000)return new Stored(null,List.of(),List.of());
    return new Stored(ReleaseClient.link("dex:"+series.iterator().next()),Releases.sorted(items),conflicts);
  }
}
