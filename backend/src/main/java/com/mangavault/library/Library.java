package com.mangavault.library;

import com.mangavault.importer.Parser;
import java.math.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class Library {
  private final JdbcTemplate db;
  @org.springframework.beans.factory.annotation.Autowired
  com.mangavault.metadata.ReadingEvidence evidence;

  // Telegram can return a clarification without rolling back its command receipt.
  public ReadingSequence.Ambiguous clarification(long owner,long id,long revision,String session,String target) {
    evidence.prepare(owner,id);
    var entry=lock(owner,id,revision);
    if(session!=null && db.queryForList("select uid from rereads where entry_id=? and uid=? and open_slot=1",
        id,session).isEmpty())throw new IllegalArgumentException("Reopen the current reread.");
    try{
      new ReadingSequence(db,id,session,evidence).corrections(Parser.clean(target),null,null);
      return null;
    }catch(ReadingSequence.Ambiguous needed){return needed;}
  }

  public ReadingSequence.Ambiguous countOptions(long owner,long id,long revision,String session){
    lock(owner,id,revision);
    if(session!=null&&db.queryForList("select uid from rereads where entry_id=? and uid=? and open_slot=1 and phase='active'",
        id,session).isEmpty())throw new IllegalArgumentException("Reopen the active reread.");
    return new ReadingSequence(db,id,session,evidence).countOptions();
  }

  // Both callers already hold the owner/revision lock and validate the active pass.
  void reduce(long owner,long id,String session,String position,Integer retained,String reportId,
              String origin,String event,boolean eligible){
    var sequence=new ReadingSequence(db,id,session,evidence);
    if(retained==null&&reportId==null)throw sequence.requireReports();
    if(db.update("""
        insert into history(entry_id,previous,current_label,source,origin,prior_read)
        select id,?,?,?,?,last_read from entries where id=? and owner=?
        """,position,position,session==null?"correction":"pass-correct",origin,id,owner)!=1)
      throw new IllegalStateException("The title changed.");
    Reading.stamp(db,id,event,session,null);
    sequence.reduce(event,reportId,retained,eligible);
    db.update("update entries set modified=now(6),revision=revision+1 where id=?",id);
  }

  public record Page(List<Map<String, Object>> rows, long total) {}

  public record Add(String title, String chapter, Long manga, String format, Boolean readNow) {
    public Add(String title,String chapter,Long manga) { this(title,chapter,manga,null,null); }
  }

  public record Edit(
      Long revision,
      String status,
      BigDecimal rating,
      Boolean favorite,
      String notes,
      String shelves,
      Long manga,
      String title) {}

  public record Step(long id,long revision,String action,String label,Integer amount,String reportId) {
    public Step(long id,long revision,String action,String label,Integer amount){this(id,revision,action,label,amount,null);}
  }

  public record Chapter(String label, boolean read, int order) {}

  static final String FROM =
      " from entries e left join catalogue c on c.id=e.manga left join release_feeds rf on"
          + " rf.feed_key=coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id)) left join artwork a on"
          + " a.entry_id=e.id ";
  // An explicitly saved "0" is a chapter. A blank position or a pass start alone isn't.
  public static final String STARTED_SQL =
      "(nullif(trim(e.chapter),'') is not null or exists(select 1 from chapters ch where ch.entry_id=e.id and ch.is_read=1)"
      + " or exists(select 1 from history ph where ph.entry_id=e.id and ph.source='reread' and not ph.undone))";

  public static boolean started(Map<String,Object> row) {
    return !Objects.toString(row.get("chapter"),"").isBlank() || Boolean.TRUE.equals(row.get("started"))
        || (row.get("started") instanceof Number n && n.intValue()!=0);
  }

  public static String statusProblem(Map<String,Object> row,String next) {
    if(Set.of("On Hold","Dropped","Rereading").contains(next) && !started(row))
      return "Save reading progress before choosing "+next+".";
    if("Plan to Read".equals(next) && started(row))
      return "Plan to Read is for titles you haven't started.";
    return null;
  }

  static final String COLUMNS =
      "select e.*, "+STARTED_SQL+"+0 as started, (e.local_bookmark or exists(select 1 from reader_marks rm where rm.owner=e.owner"
          + " and rm.manga=e.manga and rm.bookmark)) bookmark, c.edition_uid,c.managed_link,c.title canonical,c.aliases,c.cover,(a.entry_id is not null)"
          + " has_art,coalesce(e.summary_override,nullif(c.summary,''),c.managed_summary) summary,rf.latest"
          + " source_label,rf.listed_label"
          + " latest,rf.checked,rf.problem,coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id))"
          + " feed,coalesce(e.genre_override,c.genres,'') genres,coalesce(e.tag_override,c.tags,'')"
          + " tags,c.genres source_genres,c.tags source_tags,coalesce(c.format,e.edition)"
          + " format,exists(select 1 from prior_matches pm where pm.entry_id=e.id and"
          + " pm.after_revision=e.revision)"
          + " can_undo_match,c.authors,c.artists,c.community,c.total,c.url,coalesce(e.publication_override,c.publication)"
          + " publication,c.published,c.refreshed ";
  public static final List<String> STATUSES =
      List.of(
          "Unclassified",
          "Reading",
          "Completed",
          "Plan to Read",
          "On Hold",
          "Dropped",
          "Rereading");

  // Keep the feed label separate. A catalogue total can include extras missing from the index.
  static final String LISTED =
      "cast(regexp_substr(rf.listed_label,'^[0-9]+([.][0-9]+)?') as decimal(30,12))";
  static final String PUBLISHED =
      "(case when e.feed_override='off' then null when c.total>0 then greatest(c.total,coalesce("
          + LISTED + ",0)) else " + LISTED + " end)";

  static BigDecimal bound(String raw) {
    if (raw == null || raw.isBlank()) return null;
    if (!raw.matches("[0-9]{1,18}([.][0-9]{1,12})?"))
      throw new IllegalArgumentException("Enter a nonnegative chapter number.");
    return new BigDecimal(raw);
  }

  public Page list(long owner, Map<String, String> f) {
    String sql = FROM + "where e.owner=?";
    if ("true".equals(f.get("manageable"))) sql+=" and e.status not in ('Completed','Dropped')";
    var args = new ArrayList<Object>();
    args.add(owner);
    String q = f.getOrDefault("q", "").strip();
    String term = f.getOrDefault("name","").strip();
    if(term.isEmpty()) term=q;
    String coverage=f.getOrDefault("coverage","");
    if(!term.isBlank() || !coverage.isBlank()) {
      var matches = new ArrayList<Long>();
      var exact = new ArrayList<Long>();
      for(var row:db.queryForList("select e.id,e.title,e.original_title,e.chapter,e.status,c.title canonical,c.aliases,rf.latest,rf.problem"
          +FROM+"where e.owner=?",owner)) {
        if ("true".equals(f.get("manageable")) && Set.of("Completed","Dropped").contains(row.get("status"))) continue;
        if(!coverage.isBlank() && !Insights.coverage(row).equals(coverage)) continue;
        long id=((Number)row.get("id")).longValue();
        int score=term.isBlank()?2:com.mangavault.common.TitleSearch.score(term,row);
        if(score==3) exact.add(id);
        if(score>0) matches.add(id);
      }
      List<Long> selected=exact.isEmpty()?matches:exact;
      boolean broad=!q.isBlank() && coverage.isBlank() && exact.isEmpty() && f.getOrDefault("name","").isBlank();
      sql+=" and ("+(selected.isEmpty()?"false":"e.id in ("+String.join(",",Collections.nCopies(selected.size(),"?"))+")");
      args.addAll(selected);
      if(broad) {
        sql+=" or locate(?,concat_ws(' ',e.notes,e.shelves,coalesce(e.genre_override,c.genres),coalesce(e.tag_override,c.tags),c.authors,c.artists,coalesce(e.summary_override,c.summary)))>0";
        args.add(q);
      }
      sql+=")";
    }
    if ("true".equals(f.get("alertBookmarks"))) sql+=" and (e.local_bookmark or exists(select 1 from reader_marks b where b.owner=e.owner and b.manga=e.manga and b.bookmark))";
    if ("true".equals(f.get("tracked"))) sql+=" and exists(select 1 from lily_tracking lt where lt.entry_id=e.id)";
    if ("true".equals(f.get("unread"))) sql+=" and not "+STARTED_SQL;
    if ("true".equals(f.get("started"))) sql+=" and "+STARTED_SQL;
    for (String key :
        List.of("status", "format", "sync_state", "rating", "shelves", "genres", "tags")) {
      String val = f.getOrDefault(key, "");
      if (val.isBlank()) continue;
      if (key.equals("format")) {
        sql += " and coalesce(c.format,e.edition,'Unknown')=?";
        args.add(val);
        continue;
      }
      if (key.equals("sync_state")
          && Set.of("pending", "missing", "suggested", "waiting").contains(val)) {
        sql +=
            switch (val) {
              case "pending" -> " and e.sync_state in ('review','retry','queued')";
              case "missing" -> " and e.manga is null and e.sync_state<>'deferred'";
              case "waiting" -> " and e.sync_state in ('queued','retry')";
              default -> " and e.sync_state='review' and e.manga is not null";
            };
        continue;
      }
      if (key.equals("rating") && val.equals("none")) {
        sql += " and rating is null";
        continue;
      }
      sql +=
          key.equals("genres") || key.equals("tags") || key.equals("shelves")
              ? " and find_in_set(?,replace("
                  + (key.equals("genres")
                      ? "coalesce(e.genre_override,c.genres)"
                      : key.equals("tags") ? "coalesce(e.tag_override,c.tags)" : "e.shelves")
                  + ",', ',','))>0"
              : " and " + key + "=?";
      args.add(val);
    }
    if (!f.getOrDefault("publication", "").isBlank()) {
      sql += " and coalesce(e.publication_override,c.publication,'unknown')=?";
      args.add(f.get("publication"));
    }
    if ("true".equals(f.get("favorite"))) sql += " and favorite=1";
    if ("true".equals(f.get("recent"))) sql += " and last_read is not null";
    BigDecimal min = bound(f.get("minPublished")), max = bound(f.get("maxPublished"));
    if (min != null && max != null && min.compareTo(max) > 0)
      throw new IllegalArgumentException("Minimum published chapter exceeds maximum.");
    if (min != null) {
      sql += " and " + PUBLISHED + ">=?";
      args.add(min);
    }
    if (max != null) {
      sql += " and " + PUBLISHED + "<=?";
      args.add(max);
    }
    String sort =
        switch (f.getOrDefault("sort", "")) {
          case "Title" -> "e.title";
          case "Latest release", "Published chapters" -> PUBLISHED + " desc,rf.listed_label desc";
          case "Oldest" -> "e.added";
          case "Rating" -> "rating desc";
          case "Chapter" -> "position_num desc";
          case "Last read" -> "last_read desc";
          case "Modified" -> "modified desc";
          default -> "e.added desc";
        };
    if ("asc".equals(f.get("dir"))) sort=sort.replace(" desc","");
    if ("desc".equals(f.get("dir"))&&!sort.endsWith(" desc"))sort+=" desc";
    long count = db.queryForObject("select count(*)" + sql, Long.class, args.toArray());
    int size = Math.clamp(Integer.parseInt(f.getOrDefault("size", "24")), 1, 100);
    int page = Math.max(0, Integer.parseInt(f.getOrDefault("page", "0")));
    args.add(size);
    args.add((long) page * size);
    return new Page(
        db
            .queryForList(
                COLUMNS + sql + " order by " + sort + ",e.id desc limit ? offset ?", args.toArray())
            .stream()
            .map(Library::releaseState)
            .toList(),
        count);
  }

  static Map<String, Object> releaseState(Map<String, Object> e) {
    e.remove("reader_destinations");
    var total = (Number) e.get("total");
    String listed = (String) e.get("latest");
    boolean higher = !"off".equals(e.get("feed")) && total != null && total.intValue() > 0
        && com.mangavault.metadata.Releases.order(listed).compareTo(BigDecimal.valueOf(total.longValue())) < 0;
    e.put("catalogue_ahead", higher);
    e.put(
        "source_behind",
        com.mangavault.metadata.Releases.ahead(
            (String) e.get("chapter"), (String) e.get("source_label")));
    return e;
  }

  public Map<String, Object> one(long owner, long id) {
    var entry=releaseState(db.queryForMap(COLUMNS + FROM + "where e.owner=? and e.id=?", owner, id));
    var high=new java.util.concurrent.atomic.AtomicReference<>(Objects.toString(entry.get("chapter"),""));
    db.query("""
        select previous,current_label from history where entry_id=? and session_uid is null
        and not undone and source not in ('undo','status')
        """,rs->{
      for(int col=1;col<=2;col++){
        String value=rs.getString(col);
        if(com.mangavault.metadata.Releases.ahead(value,high.get()) ||
            (com.mangavault.metadata.Releases.order(high.get()).signum()<0 &&
             com.mangavault.metadata.Releases.order(value).signum()>=0)) high.set(value);
      }
    },id);
    if(com.mangavault.metadata.Releases.order(high.get()).signum()>=0) entry.put("highest_position",high.get());
    return entry;
  }

  public List<Map<String,Object>> localBookmarks(long owner) {
    return db.queryForList(COLUMNS+FROM+"where e.owner=? and e.local_bookmark order by e.modified desc",owner)
        .stream().map(Library::releaseState).toList();
  }

  public List<Map<String, Object>> favorites(long owner) {
    return db.queryForList(COLUMNS + FROM
        + "where e.owner=? and e.favorite=true order by e.modified desc,e.id desc", owner)
        .stream().map(Library::releaseState).toList();
  }

  // Resolve public cards to exactly the same projection as the title page.
  public Map<Long, Map<String, Object>> linked(long owner, List<Map<String, Object>> comics) {
    Map<Long, Map<String, Object>> result = new HashMap<>();
    if (comics.isEmpty()) return result;
    String slots = String.join(",", Collections.nCopies(comics.size(), "?"));
    List<Object> args = new ArrayList<>();
    args.add(owner);
    for (var c : comics) args.add(c.get("id"));
    for (var c : comics) args.add("mu:" + c.get("mu_id"));
    for (var c : comics)
      args.add(
          Parser.key((String) c.get("title")) + ("novel".equals(c.get("format")) ? " novel" : ""));
    var rows =
        db.queryForList(
            COLUMNS
                + FROM
                + "where e.owner=? and (e.manga in ("
                + slots
                + ") or (e.manga is null and (e.feed_override in ("
                + slots
                + ") or e.title_key in ("
                + slots
                + ")))) order by e.manga is null,e.id",
            args.toArray());
    for (var c : comics) {
      long id = ((Number) c.get("id")).longValue();
      for (var e : rows) {
        boolean same = Objects.equals(e.get("manga"), id);
        if (e.get("manga") == null) {
          var source = e.get("feed_override");
          same = c.get("mu_id") != null && ("mu:" + c.get("mu_id")).equals(source);
          if (source == null
              && (e.get("edition") == null || e.get("edition").equals(c.get("format")))
              && !"review".equals(e.get("sync_state"))
              && !"deferred".equals(e.get("sync_state")))
            same =
                e.get("title_key")
                    .equals(
                        Parser.key((String) c.get("title"))
                            + ("novel".equals(c.get("format")) ? " novel" : ""));
        }
        if (same) {
          result.put(id, releaseState(e));
          break;
        }
      }
    }
    return result;
  }

  public Map<String, Object> lock(long owner, long id, long rev) {
    var e = db.queryForMap("select e.*, "+STARTED_SQL+"+0 as started from entries e where e.owner=? and e.id=? for update", owner, id);
    if (((Number) e.get("revision")).longValue() != rev) throw new IllegalStateException();
    return e;
  }

  public long create(long owner,Add a,String origin) {
    String label=Parser.clean(a.chapter);
    // Serialize interactive creates for this owner. Restore and the import worker already own their transactions.
    if(!"Import".equals(origin)){
      db.queryForObject("select id from accounts where id=? for update",Long.class,owner);
      if(!db.queryForList("""
          select id from entries where owner=? and
            ((title_key=? and (edition is null or ? is null or edition=?)) or manga=?)
            limit 1 for update
          """,owner,Parser.key(a.title),Matches.format(a.format),Matches.format(a.format),a.manga).isEmpty())
        throw new IllegalArgumentException("Check your library for this title or choose a different edition.");
    }
    long id=add(owner,a);
    if(!label.isBlank()){
      if(Boolean.TRUE.equals(a.readNow)){
        db.update("update entries set chapter='',position_num=null where id=?",id);
        change(id,"",label,"manual",origin,null);
      }else{
        db.update("insert into history(entry_id,previous,current_label,source,origin,activity_basis) values(?,'',?,'initial',?,'position')",id,label,origin);
        Reading.stamp(db,id,null,null,null);
      }
    }
    return id;
  }

  void compatible(String format,Long manga) {
    if(format!=null && manga!=null && !format.equals(db.queryForObject(
        "select format from catalogue where id=?",String.class,manga)))
      throw new IllegalArgumentException("Choose a matching edition for this format.");
  }

  public long add(long owner, Add a) {
    String title = Parser.clean(a.title), label = Parser.clean(a.chapter);
    Parser.validate(title, label);
    String format=Matches.format(a.format);
    compatible(format,a.manga);
    db.update(
        "insert into entries(owner,title,title_key,chapter,position_num,manga,sync_state,edition)"
            + " values(?,?,?,?,?,?,?,?)",
        owner,
        title,
        Parser.key(title),
        label,
        Parser.number(label),
        a.manga,
        a.manga == null ? "queued" : "matched",format);
    long id = db.queryForObject("select last_insert_id()", Long.class);
    if (a.manga != null) adoptFavorite(db, id);
    return id;
  }

  /** Transfer this entry's own mark when any import or match links this series. */
  public static void adoptFavorite(JdbcTemplate db, long entryId) {
    db.update(
        """
        update entries e join reader_marks m on e.owner=m.owner and e.manga=m.manga
        set e.favorite=true,e.revision=e.revision+1,m.favorite=false
        where e.id=? and m.favorite=true
        """,
        entryId);
  }

  public record Score(long id, long revision) {}

  public record Ratings(List<Score> titles, BigDecimal rating) {}

  public void rate(long owner, Ratings request) {
    if (request.titles == null || request.titles.isEmpty() || request.titles.size() > 100)
      throw new IllegalArgumentException("Select between one and 100 titles");
    checkRating(request.rating);
    for (var s : request.titles.stream().sorted(Comparator.comparingLong(Score::id)).toList()) {
      lock(owner, s.id, s.revision);
      db.update(
          "update entries set rating=?,modified=now(6),revision=revision+1 where id=?",
          request.rating,
          s.id);
    }
  }

  static void checkRating(BigDecimal value) {
    if (value != null
        && (value.compareTo(BigDecimal.ONE) < 0
            || value.compareTo(BigDecimal.valueOf(5)) > 0
            || value.remainder(new BigDecimal("0.5")).signum() != 0))
      throw new IllegalArgumentException("Use half stars from 1 to 5");
  }

  @org.springframework.beans.factory.annotation.Autowired
  com.mangavault.metadata.Destinations destinations;

  public List<?> updates(long owner) {
    var rows=db.queryForList(
        """
        select e.id,e.title,e.chapter,u.before_total,u.after_total,u.detected,c.url,e.reader_pattern,
          if(e.reader_destinations is not null or c.default_destinations is not null,1,0) has_selection,
          json_unquote(json_extract(rf.releases,replace(json_unquote(
            json_search(rf.releases,'one',cast(u.after_total as char),null,'$[*].label')
          ),'.label','.readerUrl'))) chapter_url
        from updates_feed u join entries e on e.manga=u.manga
        join catalogue c on c.id=e.manga
        left join release_feeds rf on rf.feed_key=coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id))
        where e.owner=? and e.status<>'Dropped' and u.detected>=e.added order by u.detected desc limit 100
        """,
        owner);
    destinations.applyUpdates(owner,rows);
    return rows;
  }

  public record Quick(long revision, String status, Boolean favorite, Boolean bookmark, boolean confirmed) {}

  public Map<String,Object> quick(long owner,long id,Quick change,String origin) {
    var old=lock(owner,id,change.revision);
    if ((change.status!=null?1:0)+(change.favorite!=null?1:0)+(change.bookmark!=null?1:0)!=1)
      throw new IllegalArgumentException("Choose one action.");
    if(change.status!=null) {
      transition(old,change.status,change.confirmed,origin);
      db.update("update entries set status=?,modified=now(6),revision=revision+1 where id=?",change.status,id);
    } else if(change.favorite!=null) {
      db.update("update entries set favorite=?,modified=now(6),revision=revision+1 where id=?",change.favorite,id);
    } else {
      Object manga=old.get("manga");
      if(manga!=null) {
        db.update("insert into reader_marks(owner,manga,bookmark) values(?,?,?) on duplicate key update bookmark=?",
            owner,manga,change.bookmark,change.bookmark);
        db.update("delete from reader_marks where owner=? and manga=? and not bookmark and not favorite",owner,manga);
      }
      db.update("update entries set local_bookmark=? where id=?",manga==null && change.bookmark,id);
    }
    return one(owner,id);
  }

  // Caller holds the entry lock. Keep status events out of manual progress, undo and streaks.
  private void transition(Map<String,Object> old,String next,boolean confirmed,String origin) {
    if(!STATUSES.contains(next)) throw new IllegalArgumentException("Unknown reading status");
    if(next.equals(old.get("status"))) return;
    String problem=statusProblem(old,next);
    if(problem!=null) throw new IllegalArgumentException(problem);
    boolean drop="Dropped".equals(next), resume="Dropped".equals(old.get("status"));
    if(drop && !confirmed) throw new IllegalArgumentException("Confirm dropping this title first.");
    Object id=old.get("id"), owner=old.get("owner");
    db.update("update entries set status_since=now(6) where id=?",id);
    if(drop) db.update("update rereads set phase='paused' where entry_id=? and phase='active'",id);
    event(id,old.get("status"),next,origin);
    if(drop || resume) {
      // Don't deliver a backlog after resuming, including a pre-library bookmark alert.
      db.update("update lily_inbox set dismissed=true,opened=true where owner=? and (entry_id=? or manga=?)",
          owner,id,old.get("manga"));
      db.update("update notifications set mail_ok=false,chat_ok=false,opened=true where owner=? and target=? and topic<>0",owner,id);
      db.update("delete from lily_milestones where owner=? and item=concat('e',?)",owner,id);
      if(resume) db.update("""
          insert into lily_milestones(owner,item,feed,label)
          select e.owner,concat('e',e.id),f.feed_key,f.listed_label from entries e
          left join catalogue c on c.id=e.manga
          join release_feeds f on f.feed_key=coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id))
          where e.id=? and f.listed_label is not null and f.problem is null
          """,id);
    }
  }

  private void event(Object id,Object before,String after,String origin) {
    event(id,before,after,origin,null,null);
  }

  // The paired status UUID travels with the existing event UUIDs across export and restore.
  private static String statusId(String operation) {
    return UUID.nameUUIDFromBytes(("reading-status/"+operation).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
  }

  private void event(Object id,Object before,String after,String origin,String event,String reversal) {
    db.update("insert into history(entry_id,previous,current_label,source,origin) values(?,?,?,'status',?)",
        id,before,after,origin);
    Reading.stamp(db,id,event,null,reversal);
  }

  public boolean holdInactive() {
    // Add months to the actual date so a month-end anniversary can land in February.
    var due=db.queryForList("""
        select e.* from entries e where e.status='Reading' and e.chapter<>'' and e.last_read is not null
        and timestampadd(month,3,greatest(e.last_read,coalesce(e.status_since,e.last_read)))<=now(6)
        and not exists(select 1 from history h where h.entry_id=e.id and h.source='reread'
            and not h.undone and h.active_gain>0 and timestampadd(month,3,h.happened)>now(6))
        order by e.id limit 50 for update skip locked
        """);
    for(var e:due) {
      transition(e,"On Hold",false,"Automatic");
      db.update("update entries set status='On Hold',modified=now(6),revision=revision+1 where id=?",e.get("id"));
    }
    return due.size()==50;
  }

  public void edit(long owner, long id, Edit a) {
    edit(owner,id,a,false,false);
  }

  public void edit(long owner, long id, Edit a,boolean confirmed,boolean restoring) {
    if (a.revision == null) throw new IllegalArgumentException("Missing revision");
    var old = lock(owner, id, a.revision);
    checkRating(a.rating);
    if (a.status == null || !STATUSES.contains(a.status))
      throw new IllegalArgumentException("Unknown reading status");
    if(!restoring) transition(old,a.status,confirmed,"Website");
    String title = Parser.clean(a.title);
    Parser.validate(title, "");
    Long manga = a.manga == null ? (Long) old.get("manga") : a.manga;
    boolean relink = !Objects.equals(old.get("manga"), manga);
    if(relink && !restoring) compatible((String)old.get("edition"),manga);
    db.update(
        "update entries set"
            + " original_title=coalesce(original_title,title),title=?,title_key=?,status=?,rating=?,favorite=?,notes=?,shelves=?,manga=?,sync_state=?,revision=revision+1,modified=now(6)"
            + " where id=?",
        title,
        Parser.key(title),
        a.status,
        a.rating,
        Boolean.TRUE.equals(a.favorite),
        a.notes,
        a.shelves,
        manga,
        relink ? "matched" : old.get("sync_state"),
        id);
    if (relink) adoptFavorite(db, id);
  }

  public void remove(long owner, long id, long rev) {
    lock(owner, id, rev);
    db.update("delete from release_feeds where feed_key=?", "local:" + id);
    db.update("delete from entries where id=?", id);
  }

  public void move(long owner, Step s) { move(owner,s,"Website"); }

  public void move(long owner, Step s,String origin) {
    if(s.reportId!=null&&!"correct".equals(s.action)&&!"reduce".equals(s.action))throw new IllegalArgumentException("Unexpected report selection.");
    if("correct".equals(s.action))evidence.prepare(owner,s.id);
    var e = lock(owner, s.id, s.revision);
    checkProgress(e.get("status"));
    String old = (String) e.get("chapter");
    if("reduce".equals(s.action)){
      if(s.label!=null&&!s.label.isBlank())throw new IllegalArgumentException("A count correction cannot change position.");
      reduce(owner,s.id,null,old,s.amount,s.reportId,origin,UUID.randomUUID().toString(),false);
      return;
    }
    if("report".equals(s.action)){
      String end=Parser.clean(s.label);
      if(s.amount==null||s.amount<=0||end.isBlank()||old.equals(end))
        throw new IllegalArgumentException("Choose a new endpoint and a positive chapter count.");
      change(s.id,old,end,"manual",origin,null,s.amount,null);
      return;
    }
    if("boundary".equals(s.action)){
      if(started(e))throw new IllegalArgumentException("Start a separate reread to choose another starting point.");
      String start=Parser.clean(s.label);
      Parser.validate("Position",start);
      db.update("update entries set reading_start=nullif(?,''),start_edition=?,revision=revision+1,modified=now(6) where id=?",
          start,start.isBlank()?null:ReadingSequence.edition(db,s.id),s.id);
      return;
    }
    String reversal=null;
    String label =
        switch (s.action) {
          case "set","correct" -> Parser.clean(s.label);
          case "reset" -> "";
          case "add" -> {
            if(old.isEmpty() && s.amount!=null && s.amount<=0)
              throw new IllegalArgumentException("Set your first chapter before stepping back.");
            BigDecimal n = old.isEmpty() ? BigDecimal.ZERO : Parser.number(old);
            if (n == null || s.amount == null)
              throw new IllegalArgumentException("Set a numeric position first");
            var value = n.add(BigDecimal.valueOf(s.amount)).max(BigDecimal.ZERO).toPlainString();
            if (Parser.number(value) == null)
              throw new IllegalArgumentException("Position out of range");
            yield value;
          }
          case "undo" -> {
            var h =
                db.queryForMap(
                    "select h.* from history h where h.entry_id=? and not h.undone and h.source in ('manual','first','correction') "+
                    "and not exists(select 1 from history newer where newer.entry_id=h.entry_id and newer.id>h.id "+
                    "and newer.session_uid is null and newer.source not in ('manual','first','correction','undo','status')) order by h.id desc limit 1",
                    s.id);
            if (!old.equals(h.get("current_label")))
              throw new IllegalArgumentException("Progress has since changed");
            reversal=Objects.toString(h.get("event_uid"),UUID.randomUUID().toString());
            restorePairedStatus(s.id,e,h,reversal,origin);
            db.update("update history set undone=1,event_uid=? where id=?",reversal,h.get("id"));
            db.update("update entries set last_read=? where id=?", h.get("prior_read"), s.id);
            yield (String) h.get("previous");
          }
          default -> throw new IllegalArgumentException("Unknown action");
        };
    if (!old.equals(label)||reversal!=null) change(s.id, old, label, s.action.equals("undo") ? "undo" : s.action.equals("correct")?"correction":"manual",origin,reversal,"correct".equals(s.action)?s.amount:null,s.reportId);
  }

  private void restorePairedStatus(long id,Map<String,Object> entry,Map<String,Object> progress,String operation,String origin) {
    String receipt=statusId(operation);
    var links=db.queryForList("""
        select id,previous,current_label from history where entry_id=? and source='status'
        and event_uid=? and id<? and not undone for update
        """,id,receipt,progress.get("id"));
    if(links.isEmpty()) return; // Never infer an automatic change from adjacent legacy events.
    var link=links.getFirst();
    String prior=(String)link.get("previous");
    if(links.size()!=1 || !"Reading".equals(link.get("current_label")) ||
        !"Reading".equals(entry.get("status")) ||
        !Set.of("On Hold","Plan to Read","Unclassified").contains(prior) ||
        Boolean.TRUE.equals(db.queryForObject("""
            select exists(select 1 from history where entry_id=? and id>? and source='status' and not undone)
            """,Boolean.class,id,progress.get("id"))))
      throw new IllegalArgumentException("Reading status has since changed. Use Fix a mistake.");
    db.update("update history set undone=1 where id=?",link.get("id"));
    db.update("update entries set status=?,status_since=now(6) where id=?",prior,id);
    event(id,"Reading",prior,origin,null,receipt);
  }

  public void bulk(long owner, List<Step> steps) {
    steps.stream().sorted(Comparator.comparingLong(Step::id)).forEach(s -> move(owner, s));
  }

  public void change(long id, String old, String label, String source) {
    checkProgress(db.queryForObject("select status from entries where id=? for update",String.class,id));
    change(id,old,label,source,null,null);
  }

  private static void checkProgress(Object status) {
    if("Dropped".equals(status))
      throw new IllegalArgumentException("Change Dropped to Reading before updating chapters.");
  }

  private void change(long id, String old, String label, String source,String origin,String reversal) {
    change(id,old,label,source,origin,reversal,null,null);
  }

  private void change(long id,String old,String label,String source,String origin,String reversal,Integer reported,String reportId) {
    Parser.validate("entry", label);
    String operation=UUID.randomUUID().toString();
    if(("manual".equals(source)||"correction".equals(source)) && !label.isEmpty()) {
      String status=db.queryForObject("select status from entries where id=? for update",String.class,id);
      if("Plan to Read".equals(status)||("manual".equals(source)&&Set.of("Unclassified","On Hold").contains(status))) {
        db.update("update entries set status='Reading',status_since=now(6) where id=?",id);
        event(id,status,"Reading",origin,statusId(operation),null);
      }
    }
    boolean first="manual".equals(source) && old.isBlank() && Parser.number(label)!=null;
    int changes=db.update(
        "insert into history(entry_id,previous,current_label,source,origin,prior_read) select"
            + " id,chapter,?,?,?,last_read from entries where id=? and chapter=?",
        label,
        first?"first":source,
        origin,
        id,
        old);
    if(changes!=1)throw new IllegalStateException("The reading position changed.");
    Reading.stamp(db,id,operation,null,reversal);
    var sequence=new ReadingSequence(db,id,null,evidence);
    if(Set.of("manual","correction","undo").contains(source))
      sequence.record(operation,old,label,"manual".equals(source),"undo".equals(source),reported,false,reportId);
    else sequence.reconcile(label);
    db.update(
        "update entries set"
            + " chapter=?,position_num=?,last_read=if(?,now(6),last_read),modified=now(6),revision=revision+1"
            + " where id=?",
        label,
        Parser.number(label),
        "manual".equals(source)&&Boolean.TRUE.equals(db.queryForObject(
            "select active_gain>0 from history where entry_id=? and event_uid=?",Boolean.class,id,operation)),
        id);
  }

  public record HistoryView(String preference,boolean defaultVisible) {}
  public record HistoryChoice(String preference) {}

  @Transactional(readOnly=true)
  public ReadingSequence.EvidenceCheck checkReport(long owner,long event){
    var row=db.queryForMap("""
        select h.entry_id,h.credit_labels from history h join entries e on h.entry_id=e.id
        where e.owner=? and h.id=? and h.activity_basis='verified' and h.source in ('first','manual','reread')
        """,owner,event);
    long id=((Number)row.get("entry_id")).longValue();
    evidence.prepare(owner,id);
    if(evidence.loading(id,owner))return ReadingSequence.unavailable("loading",0);
    return ReadingSequence.compareEvidence(row.get("credit_labels"),ReadingSequence.edition(db,id),evidence.sequence(id,owner));
  }

  public HistoryView historyView(long owner){
    return db.queryForObject("""
        select case when a.show_reversals is null then 'inherit' when a.show_reversals then 'show' else 'hide' end,
        d.show_reversals from accounts a join history_defaults d on d.id=1 where a.id=?
        """,(r,i)->new HistoryView(r.getString(1),r.getBoolean(2)),owner);
  }

  public void setHistoryView(long owner,HistoryChoice choice,boolean global){
    String value=Objects.toString(choice.preference,"");
    if(!Set.of("inherit","show","hide").contains(value)||global&&value.equals("inherit"))
      throw new IllegalArgumentException("Choose a history setting.");
    if(global){
      if(!Boolean.TRUE.equals(db.queryForObject("select role='ADMIN' and not banned from accounts where id=? for update",Boolean.class,owner)))
        throw new org.springframework.security.access.AccessDeniedException("Administrator required");
      db.update("update history_defaults set show_reversals=? where id=1",value.equals("show"));
      db.update("insert into moderation_log(actor,action,subject) values(?,'History display',?)",owner,value);
    }else db.update("update accounts set show_reversals=? where id=?",value.equals("inherit")?null:value.equals("show"),owner);
  }

  public List<Map<String,Object>> visibleHistory(long owner,Long id){
    var view=historyView(owner);
    if(view.preference.equals("show")||view.preference.equals("inherit")&&view.defaultVisible)return history(owner,id);
    return db.queryForList("""
        select h.*,e.title from history h join entries e on e.id=h.entry_id
        where e.owner=? and (? is null or e.id=?) and not h.undone and h.reverses is null
        and h.source not in ('undo','pass-undo') order by h.id desc limit 200
        """,owner,id,id);
  }

  public List<Map<String, Object>> history(long owner, Long id) {
    return db.queryForList(
        "select h.*,e.title from history h join entries e on e.id=h.entry_id where e.owner=? and (?"
            + " is null or e.id=?) order by h.id desc limit 200",
        owner,
        id,
        id);
  }

  public List<Map<String, Object>> chapters(long owner, long id) {
    return db.queryForList(
        "select ch.* from chapters ch join entries e on e.id=ch.entry_id where owner=? and e.id=?"
            + " order by sort_no,ch.id",
        owner,
        id);
  }

  public void chapter(long owner, long id, Long key, Chapter c) {
    if(c!=null&&!c.read)evidence.prepare(owner,id);
    var entry=db.queryForMap("select * from entries where owner=? and id=? for update",owner,id);
    checkProgress(entry.get("status"));
    String old=(String)entry.get("chapter");
    boolean toggle=false,renameOnly=false;
    if(c==null){
      if(db.update("delete from chapters where entry_id=? and id=?",id,key)!=1)throw new NoSuchElementException();
    }else{
      String label=Parser.clean(c.label);
      if(label.isEmpty()||label.length()>100)throw new IllegalArgumentException("Invalid chapter label");
      if(key==null){
        db.update("insert into chapters(entry_id,label,is_read,sort_no) values(?,?,false,?)",id,label,c.order);
        toggle=c.read;
      }else{
        var prior=db.queryForMap("select is_read,sort_no from chapters where entry_id=? and id=? for update",id,key);
        toggle=(Boolean.TRUE.equals(prior.get("is_read"))||"1".equals(String.valueOf(prior.get("is_read"))))!=c.read;
        renameOnly=!toggle&&((Number)prior.get("sort_no")).intValue()==c.order;
        db.update("update chapters set label=?,sort_no=? where entry_id=? and id=?",label,c.order,id,key);
      }
      var pass=new ReadingSequence(db,id,null,evidence);
      if(toggle){
        String target=c.read?label:pass.predecessor(label);
        if(c.read && pass.includes(old,label)) target=old;
        if(!old.equals(target)){
          change(id,old,target,c.read?"manual":"correction","Website",null);
          return;
        }
      }
      if(!renameOnly)pass.reconcile(old);
    }
    db.update("update entries set modified=now(6),revision=revision+1 where id=?",id);
  }

  public Map<String, Object> stats(long owner) {
    var result =
        db.queryForMap(
            "select count(*) total,coalesce(sum(status='Reading'),0)"
                + " reading,coalesce(sum(status='Completed'),0) completed,round(avg(rating),2)"
                + " average,coalesce(sum(sync_state='review'),0) review from entries where owner=?",
            owner);
    result.put(
        "ratings",
        db.queryForList(
            "select coalesce(cast(rating as char),'Unrated') name,count(*) value from entries where"
                + " owner=? group by rating order by rating",
            owner));
    result.put(
        "statuses",
        db.queryForList(
            "select status name,count(*) value from entries where owner=? group by status", owner));
    result.put(
        "collections",
        db
            .queryForList(
                "select distinct shelves from entries where owner=? and shelves<>''",
                String.class,
                owner)
            .stream()
            .flatMap(x -> Arrays.stream(x.split(",")))
            .map(String::strip)
            .filter(x -> !x.isBlank())
            .distinct()
            .sorted()
            .toList());
    return result;
  }
}
