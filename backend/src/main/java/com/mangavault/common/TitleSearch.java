package com.mangavault.common;

import com.mangavault.importer.Parser;
import java.util.*;
import org.apache.commons.text.similarity.LevenshteinDistance;

public final class TitleSearch {
  private TitleSearch() {}
  public static String fallback(String query) {
    String base = query.replaceFirst("\\s*[\\[(][^\\[\\]()]+[\\])]\\s*$","").strip();
    if (!base.isEmpty() && !base.equals(query)) return base;
    String phrase=query.replaceFirst("(?i)\\bof\\s+(?!the\\b)","of the ");
    if(!phrase.equals(query))return phrase;
    return Arrays.stream(query.split("\\s+")).filter(s->s.length()>=3)
        .min(Comparator.comparingInt(String::length)).orElse(query);
  }

  static String articleFree(String text){
    return Parser.fuzzy(text.replaceAll("(?i)\\b(?:a|an|the)\\b"," "));
  }

  public static int score(String query, Object... names) {
    String q=Parser.fuzzy(query);
    if(q.isEmpty()) return 0;
    String simple=articleFree(query);
    int best=0;
    int limit=q.length()<5 ? 0 : q.length()<10 ? 1 : 2;
    var distance=new LevenshteinDistance(limit);
    for(Object value:names) {
      if(value==null) continue;
      for(String raw:Objects.toString(value).split(",\\s*|\\n")) {
        String name=Parser.fuzzy(raw);
        if(name.equals(q)) return 3;
        if(name.contains(q) || (!simple.isEmpty() && articleFree(raw).contains(simple))) best=2;
        else if(best<2 && ((Math.abs(q.length()-name.length())<=limit && distance.apply(q,name)>=0)
            || (name.length()>=4 && q.startsWith(name) && q.length()-name.length()<=8))) best=1;
      }
    }
    return best;
  }
  public static int score(String query, Map<String,Object> row) {
    return score(query,row.get("title"),row.get("canonical"),row.get("aliases"),row.get("original_title"));
  }

  public static void narrow(List<Map<String,Object>> rows,String q) {
    rank(rows,q,true);
  }
  public static void discover(List<Map<String,Object>> rows,String q) {
    rank(rows,q,false);
  }
  private static void rank(List<Map<String,Object>> rows,String q,boolean strict) {
    var scored=new IdentityHashMap<Map<String,Object>,Integer>();
    for(var row:rows) scored.put(row,score(q,row));
    if(strict && scored.containsValue(3)) rows.removeIf(row->scored.get(row)<3);
    else rows.removeIf(row->scored.get(row)==0 && !Parser.fuzzy(row.get("genres")+" "+row.get("tags")).contains(Parser.fuzzy(q)));
    rows.sort(Comparator.comparingInt(row->-scored.get(row)));
  }
}
