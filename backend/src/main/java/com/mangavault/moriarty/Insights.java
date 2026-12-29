package com.mangavault.moriarty;

import static com.mangavault.importer.Parser.key;
import com.mangavault.recommendation.Ranking;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.apache.commons.text.similarity.JaroWinklerSimilarity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service("moriartyInsights")
@RequiredArgsConstructor
class Insights {
  final Ranking ranking;
  final JdbcTemplate db;
  final Router router;

  record Taste(Integer score,String verdict,List<String> matches,List<String> cautions,String confidence){}
  static Taste assess(Map<String,Double> profile,Map<String,Object> title) {
    var good=new LinkedHashSet<String>();
    var weak=new LinkedHashSet<String>();
    double balance=0,weight=0;
    int evidence=0;
    for(String field:List.of("authors","genres","tags","format")){
      var signals=new LinkedHashSet<>(Ranking.tokens(title,field));
      for(String value:signals){
        double affinity=profile.getOrDefault(field+key(value),0d);
        if(affinity==0)continue;
        boolean format=field.equals("format");
        if(!format)evidence++;
        double w=(format?.25:field.equals("authors")?1.4:1)/Math.sqrt(signals.size());
        balance+=w*Math.tanh(affinity/3);
        weight+=w;
        (affinity>0?good:weak).add(value);
      }
    }
    Integer score=evidence<2?null:(int)Math.round(50+50*balance/(weight+0.6));
    return new Taste(score,score==null?"Too few clues for a percentage.":score>=70?"A promising match."
        :score<=35?"Several signals point elsewhere.":"The evidence is mixed.",
        good.stream().limit(4).toList(),weak.stream().limit(4).toList(),
        evidence<2?"Limited":evidence<5?"Some overlap":"Broader overlap");
  }
  Taste taste(long id,long manga) {
    var row=db.queryForMap("""
        select genres,tags,authors,format from catalogue c where c.id=?
        and not exists(select 1 from discovery_bans where manga=c.id)
        and not exists(select 1 from entries where owner=? and manga=c.id)
        """,manga,id);
    return assess(ranking.preferences(id).profile(),row);
  }

  record Hit(long id,String title,String format,String genres,String tags,String authors,String publication){}
  record Found(Hit hit,int points){}
  record Search(List<Hit> hits,boolean assisted){}
  static final Set<String> STOP=Set.of("a","an","the","find","me","show","with","and","in","i","want","of","about",
      "where","is","story","for","to","from","please","completed","finished","some","recommend","like","similar");
  static int points(String query,List<String> words,String title,String aliases,String metadata,String summary){
    if(query.equals(key(title)))return 1000;
    String names=key(title+" "+aliases);
    int points=0;
    for(var word:words){
      if(names.contains(word))points+=12;
      else if(metadata.contains(word))points+=7;
      else if(summary.contains(word))points+=2;
    }
    if(query.length()>=5 && new JaroWinklerSimilarity().apply(query,key(title))>.9)points+=15;
    return points;
  }
  Search search(String query,boolean external,long actor) {
    var words=Arrays.stream(query.split("[^\\p{L}\\p{N}]+")).filter(x->!x.isBlank()&&!STOP.contains(x)).distinct().limit(14).toList();
    var focus=Prompts.themes(query);
    boolean finished=query.matches(".*\\b(completed|finished)\\b.*");
    var candidates=new ArrayList<Found>();
    db.query("""
        select id,title,format,genres,tags,authors,publication,left(aliases,600) alt,left(summary,900) plot
        from catalogue c where not exists(select 1 from discovery_bans b where b.manga=c.id)
        order by refreshed desc,id limit 600
        """,(org.springframework.jdbc.core.RowCallbackHandler)r->{
      var h=new Hit(r.getLong("id"),r.getString("title"),r.getString("format"),r.getString("genres"),
          r.getString("tags"),r.getString("authors"),r.getString("publication"));
      if(finished && !Set.of("completed","finished","complete").contains(Objects.toString(h.publication,"").toLowerCase(Locale.ROOT)))return;
      for(String f:List.of("manga","manhwa","manhua","novel"))
        if(words.contains(f) && !f.equals(h.format))return;
      int p=points(query,words,h.title,Objects.toString(r.getString("alt"),""),
          key(h.genres+" "+h.tags+" "+h.format+" "+h.authors),key(Objects.toString(r.getString("plot"),"")));
      if(p>0 && (words.isEmpty() || p>=(words.contains(Objects.toString(h.format,""))&&words.size()>1?8:1)))candidates.add(new Found(h,p));
    });
    var hits=candidates.stream().sorted(Comparator.comparingInt(Found::points).reversed()).limit(8).map(Found::hit).toList();
    if(external && !focus.isEmpty() && hits.size()>1 && hits.stream().noneMatch(h->key(h.title).equals(query))){
      var result=router.order(actor,Prompts.SEARCH,new Prompts.Evidence(focus,
          hits.stream().map(h->Prompts.themes(h.genres+" "+h.tags+" "+h.format)).toList()));
      return new Search(result.order().stream().map(hits::get).toList(),result.assisted());
    }
    return new Search(hits,false);
  }
}
