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
  final Governance policy;
  final Moriarty professor;
  final Library library;
  final JdbcTemplate db;
  record Key(long owner,long chat,long linked){}
  record Turn(String text,List<Long> titles){}
  static final class ThreadState {
    volatile boolean consulting;
    volatile Instant touched=Instant.now();
    final Deque<Turn> questions=new ArrayDeque<>();
  }
  final Cache<Key,ThreadState> conversations=Caffeine.newBuilder().maximumSize(24).expireAfterAccess(Duration.ofHours(12)).build();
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
    if(available(id,true))rows.add(List.of(tap("Ask Moriarty","/professor")));
    rows.add(List.of(tap("Settings","/desk"),tap("Help","/help")));
    return buttons(chat,prefix+"📚 I’m Lily, your librarian.\n"+counts.get("titles")+" titles · "+counts.get("active_count")+" in progress · "+counts.get("favourites")+" favourites\n\nSend a title and chapter to update your place.",rows);
  }
  Map<String,Object> mode(long id,long chat,boolean on){
    var k=key(id,chat);
    conversations.invalidate(k);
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
        state.questions.clear();state.consulting=false;
      }
      boolean consult=once||state.consulting;
      if(!available(id,consult)){conversations.invalidate(k);return message(chat,"Try /library, /find or /help.");}
      String text=refine(raw,state.questions.isEmpty()?"":state.questions.getLast().text);
      if(!consult&&text.matches("who (are you|r u)\\??|hi|hello|hey"))return dashboard(id,chat,"");
      if(!consult&&text.matches(".*(your|lily.?s) (birthday|bithday|bday).*"))return message(chat,com.mangavault.common.Characters.lilyReply());
      List<Long> ids=state.questions.isEmpty()?List.of():state.questions.getLast().titles;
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
