package com.mangavault.metadata;

import static com.mangavault.importer.Parser.*;
import com.github.benmanes.caffeine.cache.*;
import com.mangavault.auth.Owner;
import com.mangavault.library.*;
import com.mangavault.metadata.MetadataProvider.Comic;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.apache.commons.text.similarity.JaroWinklerSimilarity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/match-assist")
@RequiredArgsConstructor
public class MatchAssist {
  final JdbcTemplate db;
  final Owner owner;
  final MangaBaka provider;
  final Catalogue catalogue;
  final Library library;
  final Matches matches;
  private final Cache<UUID, Approval> approvals = Caffeine.newBuilder()
      .maximumSize(4000).expireAfterWrite(Duration.ofMinutes(30)).build();

  private final Cache<UUID, List<Approval>> receipts = Caffeine.newBuilder()
      .maximumSize(200).expireAfterWrite(Duration.ofMinutes(30)).build();
  public record Receipt(UUID receipt) {}

  public record Item(long id, long revision, String title, String edition, String chapter) {
    boolean novel() { return key(title).endsWith(" novel"); }
    String query() {
      String cleanTitle = clean(title);
      return novel() ? cleanTitle.substring(0, cleanTitle.length()-6).strip() : cleanTitle;
    }
  }
  public record Check(long id, long revision) {}
  public record Suggestion(long id, String title, String format, String authors, Integer year,
                           Integer total, String url, String evidence, boolean exact, UUID choice, String provider) {}
  public record Preview(List<Suggestion> suggestions, String reason, UUID token) {}
  public record Batch(List<UUID> tokens) {}
  private record Snapshot(long actor,long entry,long revision){}
  private final Cache<Snapshot,List<Map<String,String>>> inspections=Caffeine.newBuilder()
      .maximumSize(1000).expireAfterWrite(Duration.ofMinutes(20)).build();
  public List<Map<String,String>> evidence(long actor,long entry,long revision){
    return inspections.getIfPresent(new Snapshot(actor,entry,revision));
  }
  record Approval(long owner, Item item, Comic target) {}
  record Ranked(Comic comic, String name, double score) {
    Suggestion display(UUID choice,String provider) {
      return new Suggestion(comic.id(), comic.title(), comic.format(), comic.authors(),
          comic.year(), comic.total(), comic.url(), name, score == 1, choice, provider);
    }
  }

  @GetMapping("/queue")
  public List<Item> queue() {
    return db.query("""
        select id,revision,title,edition,chapter from entries
        where owner=? and manga is null and sync_state='review' order by title_key,id
        """, (rs,i) -> new Item(rs.getLong(1),rs.getLong(2),rs.getString(3),
            rs.getString(4),rs.getString(5)), owner.id());
  }

  static List<Ranked> rank(Item item, MangaBaka.Results results) {
    var similarity = new JaroWinklerSimilarity();
    String q = key(item.query()), simple = similarName(q);
    List<Ranked> ranked = new ArrayList<>();
    for (var hit : results.hits()) {
      Ranked best = null;
      for (String alias : hit.names()) {
        String candidate=similarName(alias);
        double score=key(alias).equals(q)?1:
            sameSpelling(q,alias)?1:
            simple.isBlank()||candidate.isBlank()?0:.99*similarity.apply(simple,candidate);
        if (score >= .80 && (best == null || score > best.score))
          best = new Ranked(hit.comic(), alias, score);
      }
      if (best != null) ranked.add(best);
    }
    ranked.sort(Comparator.comparingDouble(Ranked::score).reversed()
        .thenComparing(r->!compatible(item,r.comic)));
    return ranked;
  }

  static boolean sameSpelling(String q,String alias){
    // Punctuation beside digits can distinguish volumes, ranges and decimals.
    if(q.codePoints().anyMatch(Character::isDigit)||alias.codePoints().anyMatch(Character::isDigit))return false;
    String a=fuzzy(q);
    return a.length()>=6 && a.equals(fuzzy(alias));
  }

  static String similarName(String title) {
    return fuzzy(key(title).replaceAll("^(the|a|an|my) +","").replaceAll(" +the +"," ")
        .replaceAll("[’']s\\b","").replaceFirst("^dr[.]? +","doctor "));
  }

  static boolean compatible(Item item, Comic c){
    return item.edition!=null?item.edition.equals(c.format()):item.novel()?"novel".equals(c.format()):
        Set.of("manga","manhwa","manhua","novel","oel").contains(c.format());
  }

  static String caution(Item item, List<Ranked> ranked, boolean truncated) {
    if (ranked.isEmpty()) return "No close result";
    if (ranked.getFirst().score != 1) return "Similar wording only";
    if (truncated) return "More results may exist";
    if (ranked.size() > 1 && ranked.get(1).score >= .96) return "Several possible matches";
    String q = fuzzy(item.query());
    if (q.codePointCount(0,q.length()) < 6 || q.codePoints().noneMatch(Character::isLetter))
      return "Short or numeric title";
    Comic c = ranked.getFirst().comic;
    if (item.novel() && !"novel".equals(c.format())
        || item.edition != null && !item.edition.equals(c.format())
        || item.edition == null && !item.novel() && !Set.of("manga","manhwa","manhua").contains(c.format()))
      return "Check the edition";
    if (!item.chapter.isBlank() && number(item.chapter) == null) return "Check the chapter label";
    if (c.total() != null && number(item.chapter) != null
        && number(item.chapter).compareTo(BigDecimal.valueOf(c.total())) > 0)
      return "Your chapter exceeds the listed total";
    return null;
  }

  private static IllegalArgumentException stale() {
    return new IllegalArgumentException("This selection has changed or expired. Scan the batch again.");
  }

  private Item current(Map<String,Object> row, Check check) {
    if (row.get("manga") != null || !"review".equals(row.get("sync_state"))
        || ((Number) row.get("revision")).longValue() != check.revision) throw stale();
    return new Item(check.id, check.revision, (String) row.get("title"),
        (String) row.get("edition"), (String) row.get("chapter"));
  }

  private String conflict(long account, Item item, Comic c, Map<String,Object> row) {
    if (row.get("feed_override") != null || row.get("source_url") != null
        || row.get("external_cover") != null) return "Custom source or cover";
    if (!db.queryForList("select 1 from prior_matches where entry_id=? and after_revision=?",
        item.id, item.revision).isEmpty()) return "Previous match can still be undone";
    if (!db.queryForList("""
        select 1 from entries e left join catalogue c on e.manga=c.id
        where e.owner=? and e.id<>? and (e.manga=? or e.title_key=? or c.mu_id=?) limit 1
        """, account,item.id,c.id(),key(c.title()),c.muId()).isEmpty()) return "Already in your library";
    if (!db.queryForList("select 1 from reader_marks where owner=? and manga=? and favorite=true",
        account,c.id()).isEmpty()) return "Check existing favorite";
    return null;
  }

  private boolean checkCatalogue(Item item, Comic c, boolean lock) {
    var existing = db.queryForList(
        "select title,format,mu_id,total from catalogue where id=?" + (lock ? " for update" : ""), c.id());
    if (existing.isEmpty()) return false;
    var saved = existing.getFirst();
    if (!key(c.title()).equals(key((String)saved.get("title")))
        || !c.format().equals(saved.get("format")) || !Objects.equals(c.muId(),saved.get("mu_id"))
        || saved.get("total") instanceof Number total && number(item.chapter)!=null
            && number(item.chapter).compareTo(BigDecimal.valueOf(total.longValue()))>0)
      throw new IllegalArgumentException("Catalogue details differ. Review this title separately.");
    return true;
  }

  static MangaBaka.Hit candidate(Comic c){
    var names=new LinkedHashSet<String>();
    names.add(c.title());
    if(c.aliases()!=null)for(var alias:c.aliases().split(", ",32))
      if(!alias.isBlank() && alias.length()<=500)names.add(alias);
    return new MangaBaka.Hit(c,List.copyOf(names));
  }

  @PostMapping("/preview")
  public Preview preview(@RequestBody Check check) {
    long account = owner.id();
    var row = db.queryForMap("select * from entries where owner=? and id=?",account,check.id);
    Item item = current(row,check);
    return show(item,research(item));
  }

  record Evidence(List<Ranked> ranked,Map<Long,String> providers,String reason){}
  Evidence research(Item item){
    MangaBaka.Results hits=new MangaBaka.Results(List.of(),false);
    boolean unavailable=false;
    if(provider.enabled()&&MangaBaka.allowed("MB")){
      try{
        hits=provider.candidates(item.query());
        String alt=com.mangavault.common.TitleSearch.fallback(item.query());
        if(hits.hits().isEmpty()&&!alt.equals(item.query()))hits=provider.candidates(alt);
      }catch(RuntimeException e){unavailable=true;}
    }
    var providers=new HashMap<Long,String>();
    for(var h:hits.hits())providers.put(h.comic().id(),"MangaBaka");
    var ranked=rank(item,hits);
    if(ranked.isEmpty()||ranked.getFirst().score()<1){
      var pool=new LinkedHashMap<Long,MangaBaka.Hit>();
      for(var h:hits.hits())pool.put(h.comic().id(),h);
      var cached=catalogue.savedCandidates(item.query());
      var labels=EditionSources.labels(db,cached.stream().map(Comic::id).toList());
      for(var c:cached){
        pool.putIfAbsent(c.id(),candidate(c));
        providers.putIfAbsent(c.id(),labels.getOrDefault(c.id(),"Source unknown"));
      }
      if(provider.enabled()){
        var secondary=new HashMap<Long,String>();
        for(var c:catalogue.sources.supplement(item.query(),List.of(),secondary)){
          pool.putIfAbsent(c.id(),candidate(c));
          providers.putIfAbsent(c.id(),secondary.get(c.id()));
        }
      }
      // Flattened aliases from cached data can contain commas. Require an individual choice.
      hits=new MangaBaka.Results(List.copyOf(pool.values()),true);
      ranked=rank(item,hits);
    }
    if(ranked.isEmpty()&&unavailable)throw new IllegalArgumentException("Search unavailable. Try again later.");
    String reason=caution(item,ranked,hits.truncated());
    var top=ranked.stream().limit(5).toList();
    providers.keySet().retainAll(top.stream().map(r->r.comic.id()).toList());
    return new Evidence(top,providers,reason);
  }

  Preview show(Item item,Evidence evidence){
    long account=owner.id();
    var row=db.queryForMap("select * from entries where owner=? and id=?",account,item.id);
    if(!current(row,new Check(item.id,item.revision)).equals(item))throw stale();
    var ranked=evidence.ranked;
    var providers=evidence.providers;
    String reason=evidence.reason;
    var choices=new ArrayList<Suggestion>();
    for(var result:ranked.stream().limit(5).toList()){
      Comic c=result.comic;
      UUID token=null;
      boolean allowed=compatible(item,c)&&catalogue.canonical(c.id())==c.id()&&
          (c.total()==null||number(item.chapter)==null||number(item.chapter).compareTo(BigDecimal.valueOf(c.total()))<=0);
      String block=allowed?conflict(account,item,c,row):"Check edition and chapter";
      if(block==null)try{checkCatalogue(item,c,false);}
      catch(IllegalArgumentException changed){block=changed.getMessage();}
      if(block==null){
        token=UUID.randomUUID();
        approvals.put(token,new Approval(account,item,c));
      }else if(choices.isEmpty()&&reason==null)reason=block;
      choices.add(result.display(token,providers.getOrDefault(c.id(),"Source unknown")));
    }
    inspections.put(new Snapshot(account,item.id,item.revision),choices.stream().limit(3).map(c->Map.of(
        "candidate",c.title.substring(0,Math.min(120,c.title.length())),
        "alias",c.evidence.substring(0,Math.min(100,c.evidence.length())),
        "format",Objects.toString(c.format,""),"authors",Objects.toString(c.authors,"").substring(0,Math.min(75,Objects.toString(c.authors,"").length())),
        "year",Objects.toString(c.year,""),"total",Objects.toString(c.total,""),
        "eligible",Boolean.toString(c.choice!=null))).toList());
    return new Preview(choices,reason,reason==null?choices.getFirst().choice():null);
  }

  private List<Approval> selected(long account, Batch batch) {
    if (batch.tokens == null || batch.tokens.isEmpty() || batch.tokens.size()>12) throw stale();
    var ids = new HashSet<Long>();
    var targets = new HashSet<Long>();
    var feeds = new HashSet<String>();
    var picks = new ArrayList<Approval>();
    for (UUID token : batch.tokens) {
      var a = token == null ? null : approvals.getIfPresent(token);
      if (a == null || a.owner != account || !ids.add(a.item.id) || !targets.add(a.target.id())
          || a.target.muId()!=null && !feeds.add(a.target.muId())) throw stale();
      picks.add(a);
    }
    picks.sort(Comparator.comparingLong(a -> a.item.id));
    return picks;
  }

  @Transactional
  @PostMapping("/apply")
  public Receipt apply(@RequestBody Batch batch) {
    return link(batch,false);
  }

  // Caller holds the policy row and the encompassing transaction.
  public Receipt link(Batch batch,boolean tracked) {
    long account = owner.id();
    var picks = selected(account,batch);
    for (var a : picks) {
      Item item = a.item;
      Comic c = a.target;
      var row = library.lock(account,item.id,item.revision);
      if (!current(row,new Check(item.id,item.revision)).equals(item)
          || catalogue.canonical(c.id())!=c.id() || conflict(account,item,c,row) != null) throw stale();
      // Never overwrite shared metadata or consolidate another reader's records here.
      if (!checkCatalogue(item,c,true)) catalogue.insertNew(c);
      db.update("delete from prior_matches where entry_id=?",item.id);
      db.update("""
          insert into prior_matches(entry_id,after_revision,edition,sync_state)
          select id,revision+1,edition,sync_state from entries where id=?
          """,item.id);
      db.update("""
          update entries set manga=?,sync_state='matched',revision=revision+1,modified=now(6)
          where owner=? and id=?
          """,c.id(),account,item.id);
    }
    UUID receipt = UUID.randomUUID();
    if(tracked){
      for(var a:picks)db.update("""
          insert into moriarty_actions(batch,owner,entry_id,after_revision,target) values(?,?,?,?,?)
          """,receipt.toString(),account,a.item.id,a.item.revision+1,a.target.id());
    }else receipts.put(receipt,List.copyOf(picks));
    return new Receipt(receipt);
  }

  @Transactional
  @PostMapping("/undo")
  public void undo(@RequestBody Receipt receipt) {
    long account = owner.id();
    var picks = receipt.receipt == null ? null : receipts.getIfPresent(receipt.receipt);
    if (picks == null || picks.getFirst().owner != account) throw stale();
    for (var a : picks) {
      long revision = a.item.revision+1;
      var row = library.lock(account,a.item.id,revision);
      if (!Objects.equals(row.get("manga"),a.target.id())) throw stale();
      matches.decide(a.item.id,new Matches.Decision(revision,"undo",null,null));
    }
  }
}
