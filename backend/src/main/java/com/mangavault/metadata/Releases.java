package com.mangavault.metadata;

import com.mangavault.auth.Owner;
import com.mangavault.importer.Parser;
import com.mangavault.library.Library;
import com.mangavault.metadata.ReleaseClient.Release;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class Releases {
  final JdbcTemplate db;
  final com.mangavault.common.WorkWindow window;
  final ReleaseClient client;
  final SeriesPages pages;
  final MetadataProvider provider;
  final ObjectMapper mapper;

  @org.springframework.beans.factory.annotation.Autowired
  private ReadingEvidence readingEvidence;
  @org.springframework.beans.factory.annotation.Autowired
  private Destinations destinations;

  Destinations.Panel choices(Map<String,Object> entry){
    if(destinations==null||!(entry.get("owner") instanceof Number owner)||!(entry.get("id") instanceof Number id))return null;
    return destinations.personal(owner.longValue(),id.longValue());
  }

  Destinations.Decision decision(Map<String,Object> entry,String label){
    var panel=choices(entry);
    return panel==null?null:panel.decisions().stream().filter(d->label.equals(d.label())).findFirst().orElse(null);
  }

  private static List<Release> routed(List<Release> rows,Destinations.Panel panel){
    if(panel==null||panel.decisions().isEmpty())return rows;
    var selected=new HashMap<String,Destinations.Decision>();
    for(var d:panel.decisions())selected.put(d.label(),d);
    return rows.stream().map(r->{
      var d=selected.get(r.label());
      return d==null?r:new Release(r.label(),r.date(),r.title(),d.url());
    }).toList();
  }

  public List<Release> forDelivery(long owner,Long entry,String feed){
    var rows=read(feed);
    if(entry==null||destinations==null)return rows;
    return routed(rows,destinations.personal(owner,entry));
  }

  record Shared(String title,long version){}
  List<Shared> shared(String term){
    return db.query("""
        select c.title,c.format,s.source_key,s.live_id from source_registry s
        join catalogue c on c.edition_uid=s.edition_uid
        where s.state='active' and s.link_url is null and s.live_id is not null
        and (locate(?,c.title)>0 or locate(?,c.aliases)>0)
        and not exists(select 1 from discovery_bans b where b.manga=c.id)
        order by c.title,s.priority,s.source_key limit 24
        """,(r,i)->new Shared(r.getString(1)+" · "+r.getString(2)+" · "+r.getString(3),r.getLong(4)),term,term)
        .stream().filter(x->read("registry:"+x.version).stream().anyMatch(r->r.readerUrl()!=null)).toList();
  }
  ReleaseClient.Page linked(String url,int page){return pages.page(url,page);}

  // The numeric base and the lettered part sort separately. Preserve source spelling.
  static final java.util.regex.Pattern PART =
      java.util.regex.Pattern.compile(
          "(?i)^([0-9]{1,18}(?:\\.[0-9]{1,12})?)([a-z]?)(?:\\s*[-–—]\\s*(?:([0-9]{1,18}(?:\\.[0-9]{1,12})?)([a-z]?)|([a-z])))?$");

  record Position(BigDecimal base, String part, String display) implements Comparable<Position> {
    @Override
    public int compareTo(Position other) {
      int delta = base.compareTo(other.base);
      return delta != 0 ? delta : part.compareToIgnoreCase(other.part);
    }
  }

  static Position position(String label) {
    var m = PART.matcher(Objects.toString(label, "").strip());
    if (!m.matches()) return new Position(BigDecimal.valueOf(-1), "", null);
    String base = m.group(3) != null ? m.group(3) : m.group(1);
    String part = m.group(5) != null ? m.group(5) : m.group(4) != null ? m.group(4) : m.group(2);
    return new Position(new BigDecimal(base), part, base + part);
  }

  public static BigDecimal order(String s) {
    return position(s).base;
  }

  // A deliberate first reading has a known zero baseline. Do not reinterpret old blank labels.
  public static BigDecimal recordedGain(String source,String from,String to) {
    return forwardGain("first".equals(source) && "".equals(from) ? "0" : from,to);
  }

  /** Recorded movement only. Blank is unknown and literal zero is a valid baseline. */
  public static BigDecimal forwardGain(String from,String to) {
    BigDecimal first=order(from), last=order(to);
    return first.signum()>=0 && last.compareTo(first)>0 ? last.subtract(first) : BigDecimal.ZERO;
  }

  public static int compare(String a, String b) {
    return position(a).compareTo(position(b));
  }

  public static boolean ahead(String a, String b) {
    return b != null && order(b).signum() >= 0 && compare(a, b) > 0;
  }

  @org.springframework.context.event.EventListener(
      org.springframework.boot.context.event.ApplicationReadyEvent.class)
  public void reorderExisting() {
    for (String key :
        db.queryForList(
            "select feed_key from release_feeds where ordered_parts=false and releases is not null",
            String.class)) {
      var rows = sorted(read(key));
      String latest = highest(rows);
      db.update(
          "update release_feeds set latest=?,listed_label=?,releases=?,ordered_parts=true where"
              + " feed_key=? and ordered_parts=false",
          latest,
          position(latest).display,
          mapper.writeValueAsString(rows),
          key);
    }
  }

  static String highest(List<Release> rows) {
    return rows.isEmpty() || order(rows.getFirst().label()).signum() < 0
        ? null
        : rows.getFirst().label();
  }

  static List<Release> sorted(Collection<Release> rows) {
    Map<String, Release> unique = new LinkedHashMap<>();
    for (var r : rows) unique.merge(r.label(), r,
        (first, other) -> first.readerUrl()==null && other.readerUrl()!=null ? other : first);
    return unique.values().stream()
        .sorted(Comparator.comparing((Release r) -> position(r.label())).reversed())
        .toList();
  }

  public void source(long id, String url, boolean disabled, String manual) {
    String site = ReleaseClient.url(url), key = ReleaseClient.identify(site);
    if (disabled) {
      key = "off";
      site = null;
    } else if (key != null && key.startsWith("mb:")) key = null;
    // Preserve manual lists from older backups where these hosts were bookmarks.
    if (SeriesPages.supports(key) && manual != null && !manual.isBlank()) key = "custom";
    if (manual != null && !manual.isBlank() && key != null && !"custom".equals(key) && !disabled)
      throw new IllegalArgumentException("Choose one way to track chapters. Clear your chapter list or remove the series link.");
    boolean local = "custom".equals(key) || (key == null && manual != null && !manual.isBlank());
    if (local) {
      key = "local:" + id;
      var rows = new ArrayList<Release>();
      for (var line : Objects.toString(manual, "").split("[,\\n]")) {
        String ch = Parser.clean(line).replaceFirst("(?i)^ch(?:apter)?\\.?\\s+", "");
        if (ch.isBlank()) continue;
        if (ch.length() > 100 || rows.size() >= 10000)
          throw new IllegalArgumentException("Use up to 10,000 short chapter labels.");
        rows.add(new Release(ch, "", ""));
      }
      store(key, sorted(rows), null);
    } else db.update("delete from release_feeds where feed_key=?", "local:" + id);
    db.update("update entries set source_url=?,feed_override=? where id=?", site, key, id);
  }

  public List<Release> read(String key) {
    if (key == null) return List.of();
    var rows =
        db.queryForList(
            "select releases from release_feeds where feed_key=? and releases is not null",
            String.class,
            key);
    return rows.isEmpty()
        ? List.of()
        : Arrays.asList(mapper.readValue(rows.getFirst(), Release[].class));
  }

  void store(String key, List<Release> items, Integer next) {
    String latest = highest(items);
    db.update(
        """
        insert into release_feeds(feed_key,latest,listed_label,ordered_parts,releases,checked,due,next_page)
        values(?,?,?,true,?,now(),timestampadd(hour,8,now()),?) as n
        on duplicate key update latest=n.latest,listed_label=n.listed_label,ordered_parts=true,releases=n.releases,checked=n.checked,due=n.due,next_page=n.next_page,problem=null,priority_at=null
        """,
        key,
        latest,
        position(latest).display,
        mapper.writeValueAsString(items),
        next);
  }

  public String reader(Map<String,Object> entry, String label) {
    var selected=decision(entry,label);
    if(selected!=null)return selected.url();
    var rows = ChapterReaders.apply(read((String)entry.get("feed")), (String)entry.get("reader_pattern"));
    for (var row : rows)
      if (label.equals(row.label())) return row.readerUrl();
    return null;
  }

  private static final String ACTIVE_FEEDS="""
               select coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id)) feed,e.favorite fav
                 from entries e left join catalogue c on c.id=e.manga
               union all
               select coalesce(c.managed_feed,concat('mu:',c.mu_id)),r.favorite from reader_marks r
                 join catalogue c on c.id=r.manga join lily_preferences p on p.owner=r.owner
                 where (r.favorite and p.alerts & 1) or (r.bookmark and p.alerts & 2)
             """;

  private boolean enabled(String kind){
    return provider.enabled() && Set.of("dex","mu","nu","wt","mad").contains(kind) && MangaBaka.allowed(kind);
  }

  public String feedHealth(){
    var issues=db.queryForList("""
        select substring_index(f.feed_key,':',1) kind, count(*) amount,
          if(s.feed is null,0,1) in_use,min(timestampdiff(minute,now(),f.due)) minutes_left
        from release_feeds f left join (select distinct feed from (
        """+ACTIVE_FEEDS+"""
        ) candidates) s on s.feed=f.feed_key
        where f.problem is not null group by kind,in_use
        """);
    int active=db.queryForObject("select count(*) from source_registry where state='active' and problem is not null",Integer.class);
    StringBuilder detail=new StringBuilder();
    if(active>0)detail.append("\nManaged sources · ").append(active).append(" · see Source Manager");
    for(var row:issues){
      String key=(String)row.get("kind");
      int n=((Number)row.get("amount")).intValue();
      String name=switch(key){
        case "mu" -> "MangaUpdates";
        case "dex" -> "MangaDex";
        case "nu" -> "NovelUpdates";
        case "mad" -> "MADNovels";
        case "wt" -> "WEBTOON";
        default -> "Other";
      };
      detail.append("\n").append(name).append(" · ").append(n);
      if(((Number)row.get("in_use")).intValue()==0)detail.append(" unused · cached only");
      else if(!enabled(key))detail.append(" disabled · checks paused");
      else{
        active+=n;
        int minutes=row.get("minutes_left") instanceof Number m?m.intValue():0;
        detail.append(minutes>0?" · next retry in about "+minutes+" min":" · retry due when active");
      }
    }
    return active+" active"+detail;
  }

  public boolean requestCheck(String key) {
    if (key == null || !key.contains(":") || !enabled(key.split(":",2)[0]))
      return false;
    db.update(
        """
         insert into release_feeds(feed_key,priority_at) values(?,now()) on duplicate key update
         priority_at=now(),due=if(checked is null or checked<timestampadd(minute,-5,now()),now(),due)
        """,
        key);
    return true;
  }

  public void queue(String key) {
    requestCheck(key);
  }

  @Scheduled(initialDelay = 6000, fixedDelay = 4000)
  void sync() {
    if (window.idle()) return;
    if (!provider.enabled()) return;
    var keys =
        db.queryForList(
            """
             select s.feed, max(f.priority_at) priority_at,max(s.fav) fav,min(f.due) due
             from (
             """+ACTIVE_FEEDS+"""
             ) s left join release_feeds f on s.feed=f.feed_key
             where substring_index(s.feed,':',1) in (?,?,?,?,?)
             and (f.due is null or f.due<=now())
             group by s.feed order by priority_at desc, fav desc, due, s.feed limit 1
            """,List.of("mu","dex","mad","nu","wt").stream().map(k->enabled(k)?k:null).toArray());
    if (!keys.isEmpty()) load((String) keys.getFirst().get("feed"), false);
  }

  synchronized void load(String key, boolean more) {
    if (key == null || !key.contains(":") || !enabled(key.split(":",2)[0]))
      return;
    var state =
        db.queryForList(
            "select next_page,due>now() fresh from release_feeds where feed_key=?", key);
    if (!more && !state.isEmpty() && ((Number) state.getFirst().get("fresh")).intValue() != 0)
      return;
    Integer page =
        more
            ? (state.isEmpty() ? null : (Integer) state.getFirst().get("next_page"))
            : Integer.valueOf(1);
    if (page == null) return;
    try {
      ReleaseClient.Page batch;
      if (SeriesPages.supports(key)) {
        String url = db.queryForObject("select source_url from entries where feed_override=? limit 1",
            String.class, key);
        if (!key.equals(ReleaseClient.identify(url))) return;
        batch = pages.page(url,page);
      } else batch = client.page(key, page);
      var rows = new ArrayList<>(batch.items());
      var old = read(key);
      if (!more && rows.isEmpty() && !old.isEmpty()) throw new IllegalStateException();
      if (more || batch.more() || SeriesPages.supports(key)) rows.addAll(old);
      Integer next = batch.more() ? Integer.valueOf(page + 1) : null;
      if (!more
          && batch.more()
          && !old.isEmpty()
          && !(key.startsWith("wt:") && state.getFirst().get("next_page")==null)
          && !(key.startsWith("dex:") && old.stream().anyMatch(r -> r.readerUrl()==null))
          && batch.items().stream().anyMatch(i -> i.label().equals(old.getFirst().label())))
        next = (Integer) state.getFirst().get("next_page");
      store(key, sorted(rows), next);
    } catch (RuntimeException ex) {
      db.update(
          """
          insert into release_feeds(feed_key,due,problem) values(?,timestampadd(minute,30,now()),'Source unavailable. Retrying later.') as n
          on duplicate key update due=n.due,problem=n.problem,priority_at=null
          """,
          key);
    }
  }

  Map<String, Object> info(Map<String,Object> entry) {
    String key = (String)entry.get("feed"), chapter = (String)entry.get("chapter");
    Map<String, Object> res = new HashMap<>();
    boolean remote=key!=null && (key.startsWith("mu:") || key.startsWith("dex:") || SeriesPages.supports(key));
    res.put("enabled", remote ? enabled(key.split(":",2)[0]) : provider.enabled());
    res.put("url", ReleaseClient.link(key));
    var rows = read(key);
    var panel=choices(entry);
    res.put("destinations",panel);
    res.put("items",routed(ChapterReaders.apply(rows,(String)entry.get("reader_pattern")),panel));
    res.put(
        "readLabels",
        rows.stream()
            .map(Release::label)
            .filter(s -> s.equals(chapter) || order(s).signum() >= 0 && compare(chapter, s) >= 0)
            .toList());
    com.mangavault.library.ReadingSequence.describe(db,readingEvidence,entry,res,rows.stream().map(Release::label).toList());
    res.put(
        "more",
        key != null
            && Boolean.TRUE.equals(
                db.queryForObject(
                    "select count(*)>0 from release_feeds where feed_key=? and next_page is not"
                        + " null",
                    Boolean.class,
                    key)));
    return res;
  }
}

@RestController
@RequiredArgsConstructor
class ReleaseApi {
  final Owner owner;
  final ChapterReaders readers;
  final ChapterEvidence evidence;

  private Object withEvidence(Map<String,Object> entry){
    var info=releases.info(entry);
    info.put("saved",evidence.read(entry));
    return info;
  }
  final Library library;
  final Releases releases;
  final ReleaseClient client;
  final SeriesPages pages;
  final Catalogue catalogue;
  final MetadataProvider provider;

  String key(long id) {
    return (String) library.one(owner.id(), id).get("feed");
  }

  @GetMapping("/api/library/{id}/releases")
  Object list(@PathVariable long id) {
    var entry = library.one(owner.id(), id);
    return withEvidence(entry);
  }

  @PostMapping("/api/library/{id}/readers")
  Object readers(@PathVariable long id, @RequestParam(defaultValue="1") int page) {
    return readers.links(library.one(owner.id(),id),page);
  }

  @PostMapping("/api/library/{id}/releases")
  Object refresh(@PathVariable long id, @RequestParam(defaultValue = "false") boolean more) {
    String k = key(id);
    if (more) releases.load(k, true);
    else {
      releases.queue(k);
      releases.load(k, false);
    }
    return withEvidence(library.one(owner.id(),id));
  }

  @PostMapping("/api/sources/listing")
  Map<String,String> listing(@RequestBody Map<String,String> req) {
    String raw = Objects.toString(req.get("text"),"").strip();
    if (raw.isBlank() || raw.length()>80000) throw new IllegalArgumentException("Paste a short series listing.");
    String[] parts = raw.split("(?i)latest releases?\\b",2);
    var labels = new LinkedHashSet<String>();
    var match = java.util.regex.Pattern.compile(
        "(?i)(?:^|\\s|\\|)(v[0-9]+\\s*)?(?:chapter|ch\\.?|c)\\s*([0-9]+(?:\\.[0-9]+)?[a-z]?(?:[-–][0-9]+)?)(?=\\b|$)")
        .matcher(parts[parts.length-1]);
    while (match.find() && labels.size()<1000) {
      String label = match.group(1)==null ? match.group(2) : match.group().strip().replace("|","").strip();
      if (label.length()<=100) labels.add(label);
    }
    if (labels.isEmpty()) throw new IllegalArgumentException("No chapter labels found. Include release rows like c42 or Chapter 42.");
    var result = new HashMap<String,String>();
    result.put("manual", String.join(", ",labels));
    result.put("title","");
    if (parts.length==2) {
      String title = parts[0].lines().findFirst().orElse("").strip();
      if (title.length()<=500) result.put("title",title);
      var desc = java.util.regex.Pattern.compile("(?ism)^description\\s*$(.*?)(?:^associated names|^related series|\\z)").matcher(parts[0]);
      if (desc.find() && desc.group(1).length()<=14000) result.put("summary",desc.group(1).strip());
      var genre = java.util.regex.Pattern.compile("(?im)^genre[s]?\\s*\\R([^\\r\\n]+)").matcher(parts[0]);
      if (genre.find()) {
        var taxonomy = Taxonomy.from(genre.group(1).replaceAll("\\s{2,}|\\t",", "),"");
        result.put("genre",taxonomy.genre());
        result.put("tags",taxonomy.tags());
      }
    }
    return result;
  }

  @PostMapping("/api/sources/lookup")
  Object lookup(@RequestBody Map<String, String> req) {
    String k = ReleaseClient.identify(req.get("url"));
    if (k == null || k.equals("custom"))
      throw new IllegalArgumentException(
          "This site can be saved as a reading link. Use a NovelUpdates, MADNovels, WEBTOON, MangaBaka, MangaUpdates or MangaDex link"
              + " for automatic details.");
    if (SeriesPages.supports(k)) return pages.read(req.get("url")).details();
    if (!k.startsWith("mb:")) return client.metadata(k);
    try {
      var comic = provider.get(Long.parseLong(k.substring(3)));
      catalogue.save(comic);
      return Map.of(
          "title",
          comic.title(),
          "summary",
          comic.summary(),
          "genre",
          comic.genres(),
          "tags",
          comic.tags(),
          "manga",
          comic.id(),
          "publication",
          comic.publication());
    } catch (RuntimeException ex) {
      throw new IllegalArgumentException("MangaBaka could not load that series.");
    }
  }
}
