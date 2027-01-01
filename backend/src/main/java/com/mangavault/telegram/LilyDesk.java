package com.mangavault.telegram;

import static com.mangavault.telegram.TelegramBot.*;
import com.github.benmanes.caffeine.cache.*;
import com.mangavault.importer.Parser;
import com.mangavault.library.Library;
import com.mangavault.moriarty.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class LilyDesk {
  final DeliveryPolicy deliveryPolicy;
  final LilyShelf shelf;
  final Governance policy;
  final Moriarty professor;
  final Library library;
  final com.mangavault.metadata.Releases releases;
  final JdbcTemplate db;
  record Key(long owner,long chat,long linked){}
  record Turn(String text,List<Long> titles){}
  static final class ThreadState {
    List<LilyShelf.Entry> selection=List.of();
    volatile boolean consulting;
    List<Long> recentTitles(){
      return questions.reversed().stream().map(Turn::titles).filter(ids->!ids.isEmpty()).findFirst().orElse(List.of());
    }
    volatile Instant touched=Instant.now();
    final Deque<Turn> questions=new ArrayDeque<>();
  }
  final Cache<Key,ThreadState> conversations=Caffeine.newBuilder().maximumSize(24).expireAfterAccess(Duration.ofHours(12)).build();
  record Reading(long id,long revision,String chapter){}
  final Cache<Key,Reading> sessions=Caffeine.newBuilder().maximumSize(24).expireAfterWrite(Duration.ofHours(2)).build();
  final Cache<Key,Long> mysteries=Caffeine.newBuilder().maximumSize(24).expireAfterWrite(Duration.ofMinutes(20)).build();

  Map<String,Object> findOne(long owner,String name){
    if(name.matches("#[0-9]{1,18}"))return library.one(owner,Long.parseLong(name.substring(1)));
    var page=library.list(owner,Map.of("name",name,"size","2"));
    return page.total()==1&&exact(page.rows().getFirst(),name)?page.rows().getFirst():null;
  }
  static String advance(String at,int count,List<String> labels){
    if(count<1||count>9999)return null;
    if(labels.isEmpty()){
      if(!at.isEmpty()&&!at.matches("[0-9]{1,16}"))return null;
      return Long.toString((at.isEmpty()?0:Long.parseLong(at))+count);
    }
    var seq=new TreeSet<String>(com.mangavault.metadata.Releases::compare);
    for(String label:labels){
      if(label==null||!label.matches(LilyNotes.LABEL)||!seq.add(label))return null;
    }
    if(!at.isBlank()&&(!at.matches(LilyNotes.LABEL)||!seq.contains(at)))return null;
    String current=at;
    while(count-->0){
      String next=current.isEmpty()?seq.first():seq.higher(current);
      if(next==null)return null;
      var base=com.mangavault.metadata.Releases.order(current.isEmpty()?"0":current).toBigInteger();
      var end=com.mangavault.metadata.Releases.order(next).toBigInteger();
      if(end.subtract(base).compareTo(java.math.BigInteger.ONE)>0)return null;
      if(next.matches(".*[a-zA-Z]")){
        String stem=next.substring(0,next.length()-1);
        char letter=Character.toLowerCase(next.charAt(next.length()-1));
        if(!current.equalsIgnoreCase(letter=='a'?stem:stem+(char)(letter-1)))return null;
      }
      current=next;
    }
    return current;
  }
  List<String> sequence(Map<String,Object> row){
    return releases.read((String)row.get("feed")).stream().map(r->r.label()).distinct().toList();
  }
  Map<String,Object> session(long owner,long chat,String title,boolean start){
    var row=findOne(owner,title);
    if(row==null)return message(chat,"Which edition? Use /search and then /session with its #number.");
    if(Set.of("Dropped","Completed","Rereading").contains(row.get("status")))
      return message(chat,"Check this reading status in /progress first. Use /reread for a separate pass.");
    long id=number(row,"id");
    String pos=Objects.toString(row.get("chapter"),"");
    if(!pos.isEmpty()&&!pos.matches(LilyNotes.LABEL))return message(chat,"Use /read to enter the exact chapter for this edition.");
    if(start)sessions.put(key(owner,chat),new Reading(id,number(row,"revision"),pos));
    String next=advance(pos,1,sequence(row));
    return buttons(chat,name(row)+" · "+(pos.isEmpty()?"Unread":"Chapter "+pos)+
        (start?"\nSession started. Tell me “Finished 3 more” within two hours. I’ll check before saving.":"\nReady to read?"),
        List.of(List.of(next==null?tap("Browse chapters","/chapter #"+id):tap("Find chapter "+next,"/chapter #"+id+" "+next)),
           List.of(start?tap("End session","/endsession"):tap("Start session","/begin #"+id))));
  }
  Map<String,Object> mystery(long owner,long chat,boolean reveal){
    var k=key(owner,chat);
    if(reveal){
      Long id=mysteries.getIfPresent(k);
      if(id==null)return message(chat,"That mystery expired. Try /mystery again.");
      var e=library.one(owner,id);
      return buttons(chat,name(e),List.of(List.of(tap("Open title","/progress #"+id),tap("Another mystery","/mystery"))));
    }
    var choices=db.queryForList("""
      select e.id,coalesce(nullif(e.edition,''),c.format,'Story') medium,left(c.genres,70) themes
      from entries e left join catalogue c on e.manga=c.id where e.owner=? and e.status not in ('Completed','Dropped')
        and e.chapter='' order by rand() limit 2
      """,owner);
    if(choices.isEmpty())return message(chat,"No unread mysteries left. Try /foryou.");
    var e=choices.getFirst();
    if(choices.size()>1&&Objects.equals(mysteries.getIfPresent(k),number(e,"id")))e=choices.getLast();
    mysteries.put(k,number(e,"id"));
    return buttons(chat,"A mystery from your unread shelf\n"+e.get("medium")+" · "+Objects.toString(e.get("themes"),"A surprise"),
      List.of(List.of(tap("Reveal title","/reveal"),tap("Another mystery","/mystery"))));
  }
  Map<String,Object> forgotten(long owner,long chat){
    var items=db.queryForList("""
        select e.id,e.title,e.chapter,f.listed_label latest from entries e left join catalogue c on c.id=e.manga
        left join release_feeds f on f.feed_key=coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id)) and f.problem is null
        where e.owner=? and e.status not in ('Completed','Dropped','Rereading') and e.chapter<>''
        and coalesce(e.last_read,e.modified)<timestampadd(day,-30,utc_timestamp())
        order by e.favorite desc,e.rating desc,e.last_read,e.id limit 6
        """,owner);
    var rows=new ArrayList<List<Map<String,String>>>();
    for(var item:items){
      String latest=Objects.toString(item.get("latest"),"");
      rows.add(List.of(tap(LilyMenu.shortTitle(item.get("title").toString())+" · "+item.get("chapter")+
        (latest.isBlank()?"":" / "+latest),"/progress #"+item.get("id"))));
    }
    rows.add(List.of(tap("Back","/start")));
    return buttons(chat,items.isEmpty()?"Nothing left behind this month.":"Forgotten Shelf · untouched for 30 days\nYour chapter / latest listed",rows);
  }
  Map<String,Object> why(long owner,long chat,String title){
    var row=findOne(owner,title);
    if(row==null)return message(chat,"Try /why with the title’s #number from /search.");
    long id=number(row,"id");
    String reason=db.queryForObject("""
        select case when e.status in ('Dropped','Completed') then 'Completed and dropped titles are paused.'
          when e.alerts_excluded then 'Muted across all chapter lists.'
          when not a.chat_chapters then 'Telegram chapter delivery is off.'
          when not coalesce(
        """+AlertRules.matches("p.alerts")+"""
          ,0) then 'None of your selected lists include this title.'
          when f.problem is not null then 'The source check failed. A later check may recover.'
          when f.listed_label is null then 'No confirmed release label from this source.'
          else 'Eligible for Telegram. Latest listed chapter · ' end
        from entries e join accounts a on a.id=e.owner left join catalogue c on c.id=e.manga
        left join release_feeds f on f.feed_key=coalesce(e.feed_override,c.managed_feed,concat('mu:',c.mu_id))
        left join lily_preferences p on p.owner=e.owner left join lily_tracking t on t.entry_id=e.id
        left join reader_marks r on r.owner=e.owner and r.manga=e.manga where e.owner=? and e.id=?
        """,String.class,owner,id);
    if(reason.endsWith(" · ")){
      var rules=deliveryPolicy.effective(owner,DeliveryPolicy.Channel.Telegram);
      if(!rules.allows(DeliveryPolicy.Kind.Chapter))
        reason=rules.allows(DeliveryPolicy.Kind.Threshold)?"Threshold alerts · "+rules.threshold()+" linked chapters.":"Telegram reading alerts are off.";
      else reason+=Objects.toString(row.get("latest"),"unknown")+(rules.bundle()?" · Scheduled digest":"");
    }
    var latest=db.queryForList("""
        select case when i.routed then coalesce(d.state,'No eligible send recorded')
          when i.id<=l.delivered then 'Already processed or skipped' else 'Not processed yet' end result,i.label
        from lily_inbox i join telegram_links l on l.owner=i.owner
        left join reading_delivery d on d.release_id=i.id and d.channel='Telegram' and d.slot=l.slot
          and d.created>=l.connected where i.owner=? and i.entry_id=? and l.chat_id=?
        order by i.id desc limit 1
        """,owner,id,chat);
    return buttons(chat,name(row)+"\n"+reason+"\n"+(latest.isEmpty()?"No recorded release alert for this entry.":
       "Last inbox chapter "+latest.getFirst().get("label")+" · "+latest.getFirst().get("result")),
       List.of(List.of(tap("Alert settings","/alerts"),tap("Check source","/latest #"+id))));
  }
  record Batch(Key key,List<Library.Step> changes){}
  final Cache<String,Batch> batches=Caffeine.newBuilder().maximumSize(24).expireAfterWrite(Duration.ofMinutes(5)).build();
  Key key(long owner,long chat){
    return new Key(owner,chat,db.queryForObject("""
      select unix_timestamp(l.connected)*1000000 from telegram_links l join accounts a on a.id=l.owner
      left join lily_preferences p on p.owner=l.owner where l.owner=? and l.chat_id=? and not l.paused and not a.banned and not coalesce(p.blocked,0)
      """,Long.class,owner,chat));
  }
  boolean available(long owner,boolean consult){
    var s=policy.state(owner,false,true);
    return s.global()&&s.enabled()&&s.guide()&&(!consult||policy.options().professor());
  }
  Map<String,Object> dashboard(long id,long chat,String prefix){
    var counts=db.queryForMap("select count(*) titles,count(case when status in ('Reading','Rereading') then 1 end) active_count,count(case when favorite then 1 end) favourites from entries where owner=?",id);
    var rows=new ArrayList<List<Map<String,String>>>();
    rows.add(List.of(tap("My library","/library"),tap("Continue reading","/recent")));
    rows.add(List.of(tap("New chapters","/latest"),tap("Find a story","/find")));
    rows.add(List.of(tap("For You","/foryou"),tap("Trending","/trending")));
    rows.add(List.of(tap("My activity","/month"),tap("Alerts","/alerts")));
    rows.add(List.of(tap("Forgotten Shelf","/forgotten"),tap("Mystery read","/mystery")));
    if(available(id,true))rows.add(List.of(tap("Ask Moriarty","/professor")));
    rows.add(List.of(tap("Settings","/desk"),tap("Help","/help")));
    return buttons(chat,prefix+"📚 I’m Lily, your librarian.\n"+counts.get("titles")+" titles · "+counts.get("active_count")+" in progress · "+counts.get("favourites")+" favourites\n\nSend a title and chapter to update your place.",rows);
  }
  Map<String,Object> mode(long id,long chat,boolean on){
    var k=key(id,chat);
    conversations.invalidate(k);
    shelf.clear(k);
    if(!on)return dashboard(id,chat,"Lily here. ");
    if(!available(id,true))return message(chat,"The Professor is away. Use /start to browse your library.");
    conversations.get(k,x->new ThreadState()).consulting=true;
    return buttons(chat,"Moriarty here. Give me a question, a half-remembered story or two titles to compare.",
      List.of(List.of(tap("My reading","/professor my stats"),tap("My picks","/professor my picks")),List.of(tap("Return to Lily","/lily"))));
  }
  static String refine(String raw,String last){
    String q=Parser.key(raw);
    if(q.matches("only (those )?rated above (4|four)")&&last.matches("(show )?(completed|dropped|reading|rereading)( manhwa| manga| novel| manhua)?"))
      return last+" rated above four";
    if(!last.isBlank()&&q.matches("(without|exclude|no|remove .*with) .+"))
      return last+" without "+q.replaceFirst("^(without|exclude|no|remove .*with) ","");
    return q.replaceFirst("^(mujhe |আমাকে )?(.+?) (suggest karo|dikhao|সাজেস্ট করো|দেখাও)$","recommend $2");
  }
  Map<String,Object> respond(long id,long chat,String raw,boolean once){
    Key k=key(id,chat);
    var s=policy.state(id,false,true);
    var state=conversations.get(k,x->new ThreadState());
    synchronized(state){
      if(state.touched.plusSeconds(s.minutes()*60L).isBefore(Instant.now())){
        state.questions.clear();state.consulting=false;state.selection=List.of();shelf.clear(k);
      }
      boolean consult=once||state.consulting;
      if(!available(id,consult)){conversations.invalidate(k);return message(chat,"Try /library, /find or /help.");}
      if(s.personal()){
        var local=shelf.chain(k,state,raw);
        if(local!=null){
          if(!k.equals(key(id,chat))||conversations.getIfPresent(k)!=state||!available(id,consult))return message(chat,"This conversation has ended.");
          state.touched=Instant.now();
          state.questions.addLast(new Turn(raw,List.of()));
          while(state.questions.size()>s.exchanges())state.questions.removeFirst();
          return local;
        }
      }
      state.selection=List.of();
      String text=refine(raw,state.questions.isEmpty()?"":state.questions.getLast().text);
      if(!consult&&text.matches("who (are you|r u)\\??|hi|hello|hey"))return dashboard(id,chat,"");
      if(!consult&&text.matches(".*(your|lily.?s) (birthday|bithday|bday).*"))return message(chat,com.mangavault.common.Characters.lilyReply());
      List<Long> ids=state.recentTitles();
      var reply=professor.telegram(id,text,consult,state.questions.reversed().stream().limit(4).map(Turn::text).toList().reversed(),ids);
      if(!k.equals(key(id,chat))||conversations.getIfPresent(k)!=state||!available(id,consult))return message(chat,"This conversation has ended.");
      state.touched=Instant.now();
      state.questions.addLast(new Turn(text.substring(0,Math.min(240,text.length())),reply.ids()));
      while(state.questions.size()>s.exchanges())state.questions.removeFirst();
      StringBuilder out=new StringBuilder(consult?"Moriarty · ":"").append(reply.answer());
      for(String title:reply.titles())out.append("\n• ").append(LilyMenu.shortTitle(title));
      return buttons(chat,out.toString(),List.of(List.of(tap("Find a story","/find"),tap(consult?"Return to Lily":"New conversation","/lily"))));
    }
  }
  Map<String,Object> preview(long owner,long chat,List<LilyNotes> notes){
    if(notes.size()>25)return message(chat,"Send up to 25 titles at a time.");
    var lines=new StringBuilder("Review your progress\n");
    var changes=new ArrayList<Library.Step>();
    Set<Long> seen=new HashSet<>();
    for(var n:notes){
      if(n==null){lines.append("\nUnrecognised line · skipped");continue;}
      var page=library.list(owner,Map.of("name",n.title(),"size","2"));
      lines.append("\n").append(LilyMenu.shortTitle(n.title())).append(" · ");
      if(page.total()!=1){lines.append("Check edition");continue;}
      var e=page.rows().getFirst();
      long id=((Number)e.get("id")).longValue();
      String current=Objects.toString(e.get("chapter"),"");
      if(!Parser.key(e.get("title").toString()).equals(Parser.key(n.title()))||"Dropped".equals(e.get("status"))||
          "Rereading".equals(e.get("status"))||"Completed".equals(e.get("status"))||compareChapter(n.label(),current)<=0||!seen.add(id)){
        lines.append("Skipped · check /progress #").append(id);continue;
      }
      lines.append(current.isBlank()?"Unread":current).append(" → ").append(n.label());
      changes.add(new Library.Step(id,((Number)e.get("revision")).longValue(),"set",n.label(),null));
    }
    if(changes.isEmpty())return message(chat,lines.toString());
    var code=UUID.randomUUID().toString();
    batches.put(code,new Batch(key(owner,chat),List.copyOf(changes)));
    var rows=new ArrayList<List<Map<String,String>>>();
    rows.add(List.of(tap("Save "+changes.size()+" updates","/batch "+code),tap("Cancel","/discard "+code)));
    for(var e:changes)rows.add(List.of(tap("Review #"+e.id()+" · "+e.label(),"/read #"+e.id()+" "+e.label())));
    return buttons(chat,lines.toString(),rows);
  }
  Map<String,Object> apply(long owner,long chat,String code,boolean save){
    var batch=batches.getIfPresent(code);
    if(batch==null||!batch.key.equals(key(owner,chat))||!batches.asMap().remove(code,batch))
      return message(chat,"This preview expired. Send the titles again.");
    if(!save)return message(chat,"Cancelled.");
    int applied=0;
    for(var step:batch.changes.stream().sorted(Comparator.comparingLong(Library.Step::id)).toList()){
      var row=library.one(owner,step.id());
      if(((Number)row.get("revision")).longValue()!=step.revision()||
         Set.of("Dropped","Rereading","Completed").contains(row.get("status")))continue;
      library.move(owner,step,"Telegram");
      applied++;
    }
    return message(chat,applied+" saved · "+(batch.changes.size()-applied)+" changed since preview. Use /undo with a title to reverse it.");
  }
}
