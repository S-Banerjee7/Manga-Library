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
    return new Taste(score,score==null?"Too few clues for a percentage.":score>=70?"Your reading leans toward "+String.join(" and ",good.stream().limit(2).toList())+"."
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

  // Keep fit separate from provider or local chart rank.
  Object highlights(long owner,List<Long> ids){
    if(ids==null || ids.isEmpty() || ids.size()>60 || ids.stream().anyMatch(Objects::isNull))
      throw new IllegalArgumentException("Select up to 60 editions.");
    var rows=db.queryForList("""
        select id,title,genres,tags,authors,format from catalogue c
        where not exists(select 1 from discovery_bans b where b.manga=c.id) and c.id in (
        """+String.join(",",Collections.nCopies(ids.size(),"?"))+")",ids.toArray());
    var profile=ranking.preferences(owner).profile();
    var themes=new TreeMap<String,Integer>();
    var results=new ArrayList<Highlight>();
    for(var row:rows){
      var taste=assess(profile,row);
      for(String genre:new HashSet<>(Ranking.tokens(row,"genres")))themes.merge(genre,1,Integer::sum);
      if(taste.score()!=null && taste.score()>=60)
        results.add(new Highlight((long)row.get("id"),(String)row.get("title"),taste));
    }
    return Map.of("themes",themes.entrySet().stream().filter(e->e.getValue()>1)
        .sorted(Map.Entry.<String,Integer>comparingByValue().reversed()).limit(3)
        .map(e->e.getKey()+" × "+e.getValue()).toList(),"count",rows.size(),
        "matches",results.stream().sorted(Comparator.comparingInt((Highlight h)->h.taste.score).reversed()).limit(4).toList());
  }
  record Highlight(long id,String title,Taste taste){}

  private static final java.util.regex.Pattern OMIT=java.util.regex.Pattern.compile(
      "\\b(?:no|without|avoid|exclude|excluding|limited|little)\\s+([a-z]+)\\b");
  record Filters(String terms,Set<Prompts.Signal> excluded,boolean finished){
    boolean accepts(Set<Prompts.Signal> genres,Object publication){
      return Collections.disjoint(excluded,genres) && (!finished ||
          Set.of("completed","finished","complete").contains(key(Objects.toString(publication,""))));
    }
  }
  static Filters filters(String text){
    var excluded=EnumSet.noneOf(Prompts.Signal.class);
    text=text.replaceAll("\\b(novel|manga|manhwa|manhua)s\\b","$1");
    String remaining=OMIT.matcher(key(text)).replaceAll(match->{
      var terms=Prompts.themes(match.group(1));
      excluded.addAll(terms);
      return terms.isEmpty()?match.group():"";
    }).strip();
    return new Filters(remaining,Set.copyOf(excluded),remaining.matches(".*\\b(completed|finished)\\b.*"));
  }
  List<Map<String,Object>> picks(long owner,String q){
    var filters=filters(q);
    String format=List.of("manga","novel","manhwa","manhua").stream().filter(filters.terms::contains).findFirst().orElse("");
    var requested=Prompts.themes(filters.terms);
    var profile=ranking.preferences(owner).profile();
    var rows=ranking.batch(owner,format,List.of());
    var candidates=new ArrayList<Map<String,Object>>();
    for(var row:rows){
      var categories=Prompts.themes(row.get("genres")+" "+row.get("tags")+" "+row.get("format"));
      if(!filters.accepts(categories,row.get("publication")) || !categories.containsAll(requested))continue;
      var taste=assess(profile,row);
      row.put("fit",Objects.requireNonNullElse(taste.score,50));
      if(!taste.cautions.isEmpty())row.put("reason",row.get("reason")+" · Check "+String.join(", ",taste.cautions));
      candidates.add(row);
    }
    candidates.sort(Comparator.comparingInt((Map<String,Object> r)->(int)r.get("fit")).reversed());
    // Give distinct creators a chance without drawing in any ineligible titles.
    Set<Object> seen=new HashSet<>();
    List<Map<String,Object>> picks=new ArrayList<>();
    for(var row:candidates)if(Objects.toString(row.get("authors"),"").isBlank() || seen.add(row.get("authors")))picks.add(row);
    for(var row:candidates)if(!picks.contains(row))picks.add(row);
    return picks.stream().limit(5).toList();
  }

  static Set<String> traits(Hit h){
    var values=new LinkedHashSet<String>();
    for(String field:List.of(Objects.toString(h.genres,""),Objects.toString(h.tags,""),Objects.toString(h.authors,"")))
      for(String item:field.split(","))if(!item.isBlank())values.add(key(item));
    return values;
  }
  Object related(String query){
    boolean compare=query.startsWith("compare ");
    String subject=query.replaceFirst("^(?:find )?(?:compare |.*?similar to |.*?like |adaptations of |related to )","")
        .replaceFirst("[?!.]+$","");
    String[] wanted=compare?subject.split(" (?:vs[.]?|and|with) ",2):new String[]{subject};
    if(compare && wanted.length!=2)return new Moriarty.Hint("Try “Compare Title A vs Title B”.","/explore");
    var anchors=new ArrayList<Hit>();
    for(String name:wanted){
      var exact=db.query("""
          select id,title,format,genres,tags,authors,publication from catalogue c
          where (title=? or find_in_set(?,replace(aliases,', ',','))>0)
          and not exists(select 1 from discovery_bans b where b.manga=c.id) limit 2
          """,(r,i)->new Hit(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7)),name,name);
      if(exact.size()!=1)return new Moriarty.Hint("I need one exact catalogue title for “"+name+"”. Check the edition in Search.","/explore");
      anchors.add(exact.getFirst());
    }
    var first=anchors.getFirst();
    var shared=traits(first);
    if(compare){
      shared.retainAll(traits(anchors.getLast()));
      String common=shared.isEmpty()?"No shared genre, tag or creator is recorded.":"In common · "+String.join(", ",shared.stream().limit(5).toList());
      return Map.of("hits",anchors,"answer",common+" Publication · "+Objects.toString(first.publication,"unknown")+" / "+Objects.toString(anchors.getLast().publication,"unknown")+".");
    }
    var pool=db.query("""
        select id,title,format,genres,tags,authors,publication from catalogue c where c.id<>?
        and not exists(select 1 from discovery_bans b where b.manga=c.id)
        order by (title=?) desc,refreshed desc,id
        """,(r,i)->new Hit(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7)),first.id,first.title);
    var ranked=new ArrayList<Found>();
    for(var h:pool){
      var overlap=traits(h);
      overlap.retainAll(shared);
      boolean same=key(first.title).equals(key(h.title));
      if(query.contains("adaptations of")?same&&!Objects.equals(first.format,h.format):!overlap.isEmpty())
        ranked.add(new Found(h,overlap.size()+(same?10:0)));
    }
    return Map.of("hits",ranked.stream().sorted(Comparator.comparingInt(Found::points).reversed()).limit(6).map(Found::hit).toList(),
        "answer",ranked.isEmpty()?"No clear overlap in the catalogue.":"Related by name or shared credits, genres and tags. Verify any adaptation against the source.");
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
    String terms=query.replaceFirst("^find ","").replace("novels","novel")
        .replace("manhwas","manhwa").replace("manhuas","manhua").replace("mangas","manga");
    var filters=filters(terms);
    String cleaned=filters.terms;
    terms=cleaned;
    var words=Arrays.stream(terms.split("[^\\p{L}\\p{N}]+")).filter(x->!x.isBlank()&&!STOP.contains(x)).distinct().limit(14).toList();
    var focus=Prompts.themes(terms);
    var candidates=new ArrayList<Found>();
    db.query("""
        select id,title,format,genres,tags,authors,publication,left(aliases,600) alt,left(summary,900) plot
        from catalogue c where not exists(select 1 from discovery_bans b where b.manga=c.id)
        order by (title=?) desc,(find_in_set(?,replace(aliases,', ',','))>0) desc,refreshed desc,id
        """,(org.springframework.jdbc.core.RowCallbackHandler)r->{
      var h=new Hit(r.getLong("id"),r.getString("title"),r.getString("format"),r.getString("genres"),
          r.getString("tags"),r.getString("authors"),r.getString("publication"));
      for(String f:List.of("manga","manhwa","manhua","novel"))
        if(words.contains(f) && !f.equals(h.format))return;
      String labels=key(h.genres+" "+h.tags);
      if(!filters.accepts(Prompts.themes(labels+" "+h.format),h.publication))return;
      int p=points(cleaned,words,h.title,Objects.toString(r.getString("alt"),""),
          key(h.genres+" "+h.tags+" "+h.format+" "+h.authors),key(Objects.toString(r.getString("plot"),"")));
      if(words.contains("murim") && labels.contains("martial arts"))p+=6;
      if(words.contains("intelligent") && (labels.contains("genius")||labels.contains("strategist")))p+=6;
      if(words.contains("returns") && labels.contains("regression"))p+=5;
      if(words.isEmpty() && (filters.finished || !filters.excluded.isEmpty()))p=1;
      if(p>0 && (words.isEmpty() || p>=(words.contains(Objects.toString(h.format,""))&&words.size()>1?8:1)))candidates.add(new Found(h,p));
    },cleaned,cleaned);
    var hits=candidates.stream().sorted(Comparator.comparingInt(Found::points).reversed()).limit(8).map(Found::hit).toList();
    if(external && !focus.isEmpty() && hits.size()>1 && hits.stream().noneMatch(h->key(h.title).equals(cleaned))){
      var result=router.order(actor,Prompts.SEARCH,new Prompts.Evidence(focus,
          hits.stream().map(h->Prompts.themes(h.genres+" "+h.tags+" "+h.format)).toList()));
      return new Search(result.order().stream().map(hits::get).toList(),result.assisted());
    }
    return new Search(hits,false);
  }
}
