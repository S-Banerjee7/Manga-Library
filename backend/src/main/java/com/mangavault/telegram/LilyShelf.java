package com.mangavault.telegram;

import com.github.benmanes.caffeine.cache.*;
import com.mangavault.auth.ReaderTime;
import com.mangavault.library.*;
import com.mangavault.moriarty.Governance;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import static com.mangavault.telegram.TelegramBot.*;

@Service
class LilyShelf {
  final JdbcTemplate db;
  final Governance policy;
  LilyShelf(JdbcTemplate db,Governance policy){this.db=db;this.policy=policy;}
  record Entry(long id,long revision,String title,String chapter,String format,String aliases,Double rating,String shelves){}
  record Preview(LilyDesk.Key key,List<Entry> entries,String shelf){}
  final Cache<String,Preview> pending=Caffeine.newBuilder().maximumSize(32).expireAfterWrite(Duration.ofMinutes(5)).build();
  void clear(LilyDesk.Key key){pending.asMap().entrySet().removeIf(e->e.getValue().key.equals(key));}
  static final Pattern selection=Pattern.compile("(?i)^(?:(?:show|list)(?: me)? )?(?:my )?(completed|dropped|reading|rereading|unread|favourites|favorites)(?: (manhwa|manga|manhua|novels?))?[?.!]*$");
  static final Pattern rating=Pattern.compile("(?i)^only (?:those )?(?:rated |rated at )?(?:above|over|higher than) (four|[0-4](?:\\.5)?)[?.!]*$");
  static final Pattern collect=Pattern.compile("(?i)^add (?:the )?(unread )?(novels|these|them|those) to (?:my collection )?([^,\\p{Cntrl}]{1,100})$");
  static final String QUERY="""
    select e.id,e.revision,e.title,e.chapter,lower(coalesce(nullif(e.edition,''),c.format,'')),concat_ws(',',c.title,c.aliases),e.rating,e.shelves
    from entries e left join catalogue c on c.id=e.manga where e.owner=?
    """;
  List<Entry> read(long owner,String condition,Object... params){
    var args=new ArrayList<Object>();args.add(owner);Collections.addAll(args,params);
    return db.query(QUERY+condition,(r,i)->new Entry(r.getLong(1),r.getLong(2),r.getString(3),r.getString(4),
      r.getString(5),r.getString(6),r.getObject(7)==null?null:r.getDouble(7),r.getString(8)),args.toArray());
  }
  static Set<String> names(Entry entry){
    var names=new HashSet<String>();
    for(String name:(entry.title+"\n"+entry.aliases).split("[,\\n|;]")){
      String clean=name.strip().toLowerCase(Locale.ROOT).replaceFirst("\\s*\\((?:web novel|novel|light novel|manhwa|manga|manhua)\\)$","").strip();
      if(clean.length()>=3)names.add(clean);
    }
    return names;
  }
  static boolean isNovel(Entry entry){return entry.format.contains("novel");}
  static List<Entry> novels(List<Entry> source,List<Entry> candidates){
    var keys=new HashSet<String>();
    for(Entry e:source)keys.addAll(names(e));
    return candidates.stream().filter(LilyShelf::isNovel).filter(e->!Collections.disjoint(keys,names(e))).limit(12).toList();
  }
  Map<String,Object> chain(LilyDesk.Key key,LilyDesk.ThreadState state,String text){
    String raw=text.strip();
    var first=selection.matcher(raw);
    var filter=rating.matcher(raw);
    var add=collect.matcher(raw);
    boolean related=raw.matches("(?i)^(which|do any)( of (these|them|those))? (have|has) (a )?(web |light )?novels?[?.!]*$");
    if(!first.matches()&&!filter.matches()&&!add.matches()&&!related)return null;
    long owner=key.owner(),chat=key.chat();
    List<Entry> current=state.selection;
    String intro="Here are the latest matches on your shelf, up to twelve.";
    if(first.matches()){
      String status=first.group(1).toLowerCase(Locale.ROOT);
      String format=Objects.toString(first.group(2),"").toLowerCase(Locale.ROOT).replace("novels","novel");
      current=read(owner," and (case when ?='unread' then not "+com.mangavault.library.Library.STARTED_SQL+" when ? in ('favorites','favourites') then e.favorite else lower(e.status)=? end) "+
        " and (?='' or lower(coalesce(nullif(e.edition,''),c.format,''))=?) order by e.modified desc,e.id limit 12",status,status,status,format,format);
    }else if(current.isEmpty()){
      return message(chat,"Choose a shelf first. Try “Show completed manhwa”.");
    }else if(filter.matches()){
      double min=filter.group(1).equalsIgnoreCase("four")?4:Double.parseDouble(filter.group(1));
      current=current.stream().filter(e->e.rating!=null&&e.rating>min).toList();
      intro="From the same list, rated above "+min+".";
    }else if(related){
      current=novels(current,read(owner," and lower(coalesce(nullif(e.edition,''),c.format,'')) like '%novel%' order by e.modified desc,e.id limit 500"));
      intro="Possible novels in your library, matched by title or alias. Check the edition before adding.";
    }else{
      String shelf=add.group(3).strip().replaceFirst("[.]$","").strip();
      if(shelf.isEmpty())return message(chat,"Which collection?");
      var selected=current.stream().filter(e->add.group(1)==null||e.chapter.isBlank())
        .filter(e->!add.group(2).equalsIgnoreCase("novels")||isNovel(e))
        .filter(e->!Shelves.names(e.shelves).contains(shelf)).toList();
      if(selected.isEmpty())return message(chat,"No new titles in this selection fit that request.");
      clear(key);
      String code=nonce();
      pending.put(code,new Preview(key,selected,shelf));
      return buttons(chat,"Add to "+shelf+"?\n"+list(selected)+"\nYour other collections stay in place.",
        List.of(List.of(tap("Add "+selected.size(),"/put "+code),tap("Cancel","/skipput "+code))));
    }
    clear(key);
    state.selection=current;
    if(current.isEmpty())return message(chat,related?"I couldn’t confirm a matching novel on your shelf. Try /find.":"No matches in that selection.");
    return buttons(chat,intro+"\n"+list(current),List.of(List.of(tap("My library","/library"),tap("New conversation","/lily"))));
  }
  static String list(List<Entry> entries){
    var out=new StringBuilder();
    for(var e:entries)out.append("\n• ").append(LilyMenu.shortTitle(e.title)).append(" · ").append(e.chapter.isBlank()?"Unread":e.chapter)
      .append(e.rating==null?"":" · ★ "+e.rating);
    return out.toString();
  }
  // Caller holds the verified Telegram update transaction. Never accept entry IDs from callback text.
  Map<String,Object> confirm(LilyDesk.Key key,String code,boolean save){
    var preview=pending.getIfPresent(code);
    if(preview==null||!key.equals(preview.key)||!pending.asMap().remove(code,preview))return message(key.chat(),"That selection expired.");
    if(!save)return message(key.chat(),"Cancelled.");
    long owner=key.owner();
    var permission=policy.state(owner,true,true);
    if(!permission.global()||!permission.guide()||!permission.enabled()||!permission.personal())return message(key.chat(),"Assistance is off.");
    db.queryForObject("select id from accounts where id=? for update",Long.class,owner);
    var values=new TreeMap<Long,String>();
    for(var e:preview.entries.stream().sorted(Comparator.comparingLong(Entry::id)).toList()){
      var rows=db.queryForList("select shelves from entries where owner=? and id=? and revision=? for update",owner,e.id,e.revision);
      if(rows.size()!=1)return message(key.chat(),"A title changed. Please review the selection again.");
      var set=Shelves.names(rows.getFirst().get("shelves"));
      if(!set.add(preview.shelf))return message(key.chat(),"The collection changed. Please check it again.");
      values.put(e.id,String.join(", ",set));
    }
    String batch=UUID.randomUUID().toString();
    db.update("insert into collection_names(owner,name) values(?,?) on duplicate key update name=name",owner,preview.shelf);
    for(Entry e:preview.entries){
      db.update("update entries set shelves=?,revision=revision+1,modified=now(6) where owner=? and id=?",values.get(e.id),owner,e.id);
      db.update("insert into moriarty_actions(batch,owner,entry_id,after_revision,shelf) values(?,?,?,?,?)",batch,owner,e.id,e.revision+1,preview.shelf);
    }
    return message(key.chat(),"Added "+values.size()+" to "+preview.shelf+". Undo individual additions in Settings → Action history.");
  }
  Map<String,Object> challenge(long owner,long chat){
    var zone=ReaderTime.zone(db,owner);
    var start=YearMonth.now(zone).atDay(1);
    var result=db.queryForMap("""
      select count(distinct e.id) titles
      from entries e join history h on e.id=h.entry_id where e.owner=? and not h.undone and h.source in ('manual','first','reread') and (h.active_gain is null or h.active_gain>0)
      and (h.report_day>=? and h.report_day<? or h.report_day is null and h.happened>=from_unixtime(?) and h.happened<from_unixtime(?))
      """,owner,start,start.plusMonths(1),start.atStartOfDay(zone).toEpochSecond(),start.plusMonths(1).atStartOfDay(zone).toEpochSecond());
    int total=(int)LilyNews.num(result,"titles");
    return buttons(chat,"This month · Read three different titles\n"+Math.min(3,total)+" of 3 · "+
      (total>=3?"You did it!":"Pick up any book, whenever you like.")+"\nCounts titles with recorded activity. No streak required.",
      List.of(List.of(tap("Try a mystery","/mystery"),tap("Continue","/recent")),List.of(tap("Back","/desk"))));
  }
}
