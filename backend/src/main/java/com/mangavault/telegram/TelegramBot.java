package com.mangavault.telegram;

import com.mangavault.auth.ReaderTime;

import com.mangavault.common.WorkWindow;
import com.mangavault.importer.Parser;
import com.mangavault.library.Library;
import com.mangavault.metadata.Releases;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TelegramBot {
  final JdbcTemplate db;
  final Library library;
  final com.mangavault.library.Reading reading;
  final Releases releases;
  final WorkWindow window;
  final TelegramGateway gateway;
  final LilySettings settings;
  final LilyNews news;
  final com.mangavault.metadata.LilySources sources;

  final com.mangavault.backup.Portability files;
  private final java.util.concurrent.Semaphore lookups=new java.util.concurrent.Semaphore(2);
  final java.util.concurrent.Semaphore sending=new java.util.concurrent.Semaphore(1);
  final LilyMenu menu;
  final LilyDesk desk;
  final LilyFiles attachments;
  @Transactional
  public Map<String,Object> attachment(long bot,long update,long chat,LilyFiles.Input input){
    return handle(bot,update,chat,"/attachment",0,input);
  }
  final com.mangavault.metadata.LilySearch search;

  void deliver(long owner,long chat,String type) {
    if(!sending.tryAcquire()){gateway.send(message(chat,"📚 Another export is finishing. Try /export again shortly."));return;}
    try{
      byte[] data=files.export(owner,type).getBytes(java.nio.charset.StandardCharsets.UTF_8);
      if(db.queryForObject("select count(*) from telegram_links l join accounts a on a.id=l.owner where l.owner=? and chat_id=? and not paused and not a.banned and not exists(select 1 from lily_preferences p where p.owner=l.owner and p.blocked)",Integer.class,owner,chat)!=1)return;
      if(gateway.document(chat,type,data))return;
    }catch(Exception unavailable){
      // The Telegram endpoint can contain credentials.
    }finally{sending.release();}
    gateway.send(message(chat,"📚 I couldn’t send this file. Download it in Backup & Restore instead. Chat exports are limited to about 8.39 MB."));
  }

  static final String STAFF="""

      /admin — Review chats and chapter feed issues
      /unlink — Disconnect this chat after confirmation
      /backup — Start a database backup after confirmation
      """;
  static final String STATUS="""

      /backupstatus — Check backup progress
      /backups — View recent backups and verification
      /dbstatus — Check database health
      """;
  static final String HELP = """
      /start — Open the reading menu
      /library — Browse your library
      /search — Find a title in your library
      /recent — See what you read recently
      /status — Filter titles or change reading status
      /read — Save the chapter you finished
      /undo — Review and undo a progress change
      /reread — Start or update a separate reread
      /latest — Check chapter releases for tracked titles
      /chapter — Open a library chapter without saving progress
      /find — Browse chapters on reading sites
      /catalog — Look up series in tracking catalogues
      /trending — Explore popular titles by format
      /foryou — Get personal recommendations
      /professor — Ask Moriarty when enabled
      /lily — Return to Lily and clear the conversation
      /session — Start a reading session
      /why — Check chapter alert eligibility
      /add — Add a title to your library
      /remove — Remove a title after confirmation
      /weekly — See this week’s reading progress
      /month — See your monthly reading recap
      /alerts — Choose which updates to receive
      /export — Download your personal library
      /cancel — Cancel pending changes
      /help — Learn commands with examples
      """;

  Map<String,Object> guide(long owner,long chat,String arg){
    int index=arg.matches("[1-4]")?Integer.parseInt(arg)-1:0;
    String staff=admin(owner)?"\n\nAdmin · /admin reviews connections and feed problems. /unlink asks before disconnecting this chat. /backup asks before starting a full backup.":"";
    if(!staff.isEmpty()||moderator(owner))staff+="\nStaff · /dbstatus checks database health. /backupstatus shows progress and /backups lists recovery points.";
    String[] pages={
      """
      📚 Your shelf

      /start opens the main menu. Browse with /library or try /search Garden. Tap a title to see your place, next chapter and tracking. Use its number for a precise match, like /progress #42.

      /recent lists your recent reads. /status lets you browse by reading status. Try /status Garden to change one.

      /add Garden saves an unread title. /remove #42 asks before removing it. /cancel clears pending changes."""+staff,
      """
      📖 Opening a chapter or saving your place

      /chapter Garden 21 looks for a link to chapter 21. Opening it leaves your progress alone.

      /read Garden 21 shows a preview. Check the edition and tap Save when you finish. You can also send Garden 21 or forward a chapter post.

      /undo #42 previews a reversal. Use /reread #42 for a separate reading pass.""",
      """
      🔎 Finding your next story

      /find Garden lets you choose a reading source, then a series and a chapter. Only chapters with available links can open directly.

      /catalog Garden looks up series information on tracking sites. Choose a site to share your search with it.

      /trending shows popular titles by format. /foryou uses your reading and ratings to suggest stories.""",
      """
      🔔 Releases and reports

      /alerts sets your tracking preferences. Use /tracking to edit the custom list. /latest checks chapter listings for your selections. Tap Refresh to see updated results or try /latest Garden for one library title.

      /session Garden sets up a reading session. Tell me “Finished 3 more” and review before saving. /why Garden checks your alerts. Try /forgotten or /mystery for a book already on your shelf.
      Try “Show completed manhwa”, “Only those rated above four”, then “Which have novels?”. Review before adding to a collection. /challenge shows your monthly reading goal.
      /professor opens Moriarty when available. /lily clears the conversation and brings you back.
      /weekly and /month summarize your reading. /export lets you choose a personal library file and asks before sending it here."""
    };
    var nav=new ArrayList<Map<String,String>>();
    if(index>0)nav.add(tap("← Previous","/help "+index));
    if(index+1<pages.length)nav.add(tap("Next →","/help "+(index+2)));
    return buttons(chat,pages[index]+"\n\nGuide · "+(index+1)+" of "+pages.length,List.of(nav,List.of(tap("Reading menu","/start"))));
  }

  static final String INTRO = """
      🌙 Welcome to Glypharyn. I’m Lily, the librarian on the late shift.

      📚 I’ll keep your place on every shelf. Send me a title and chapter like Garden 21, or forward a release post. I’ll show you what I found before I move your bookmark. Older posts leave your place untouched.

      🔔 Tell me which stories to watch and I’ll bring news of new chapters. You can also peek at the latest releases or pick up your last read.

      Where shall we begin? Tap a shelf below or use /help for examples.""";
  static final String CONNECT = "🔐 Please verify your account to continue.";

  @Transactional
  public String issue(long account) {
    db.queryForObject("select id from accounts where id=? and banned=false for update",Long.class,account);
    if (!db.queryForList("select owner from lily_preferences where owner=? and blocked=true",account).isEmpty())
      throw new IllegalArgumentException("Linking has been disabled by an administrator.");
    db.update("delete from telegram_links where owner=? and chat_id is null",account);
    var slots=db.queryForList("select slot from telegram_links where owner=?",Integer.class,account);
    if(slots.size()>=2) throw new IllegalArgumentException("Disconnect one of your two chats first.");
    String code=nonce();
    db.update("insert into telegram_links(owner,slot,code_hash,expires) values(?,?,?,timestampadd(minute,5,now()))",
        account,slots.contains(1)?2:1,TelegramGateway.digest(code));
    return code;
  }

  static String nonce() {
    return UUID.randomUUID().toString().replace("-","");
  }

  public static Map<String,Object> message(long chat, String text) {
    Map<String,Object> reply = new HashMap<>();
    reply.put("method","sendMessage");
    reply.put("chat_id",chat);
    reply.put("text",text);
    reply.put("link_preview_options",Map.of("is_disabled",true));
    return reply;
  }

  static Map<String,String> tap(String label,String command) {
    return Map.of("text",label,"callback_data",command);
  }

  public static Map<String,Object> buttons(long chat,String text,List<List<Map<String,String>>> rows) {
    var reply = message(chat,text);
    if (!rows.isEmpty()) {
      var keyboard = new ArrayList<>(rows);
      // Closing a browser must never cancel a separate pending confirmation.
      if (rows.stream().flatMap(List::stream).noneMatch(b -> "/cancel".equals(b.get("callback_data")) || "/dismiss".equals(b.get("callback_data"))))
        keyboard.add(List.of(tap("Close", "/dismiss")));
      reply.put("reply_markup",Map.of("inline_keyboard",keyboard));
    }
    return reply;
  }

  // The receipt and the command share a transaction, including history and undo.
  @Transactional
  public Map<String,Object> handle(long bot,long update,long chat,String raw) {
    return handle(bot,update,chat,raw,0);
  }
  @Transactional
  public Map<String,Object> handle(long bot,long update,long chat,String raw,long messageId) {
    return handle(bot,update,chat,raw,messageId,null);
  }
  private Map<String,Object> handle(long bot,long update,long chat,String raw,long messageId,LilyFiles.Input input){
    if (db.update("insert ignore into telegram_updates(bot_id,update_id) values(?,?)",bot,update)==0)
      return Map.of();
    db.update("delete from telegram_updates where received<timestampadd(day,-3,now()) limit 20");
    String[] parts = Parser.clean(raw).split(" ",2);
    String command = parts[0].split("@",2)[0].toLowerCase(Locale.ROOT);
    String arg = parts.length>1 ? parts[1] : "";
    var owners = db.queryForList("""
        select l.owner from telegram_links l join accounts a on a.id=l.owner
        left join lily_preferences p on p.owner=l.owner
        where l.chat_id=? and a.banned=false and l.paused=false and coalesce(p.blocked,0)=0 for update
        """,Long.class,chat);
    if (owners.isEmpty()) {
      if(db.queryForObject("select count(*) from telegram_links where chat_id=?",Integer.class,chat)>0) return message(chat,CONNECT);
      if ((command.equals("/start") || command.equals("/link")) && arg.matches("[0-9a-f]{32}")) {
        int linked = db.update("""
            update telegram_links l join accounts a on a.id=l.owner
            left join lily_preferences p on p.owner=l.owner
            set l.chat_id=?,l.code_hash=null,l.expires=null,l.connected=now()
            where l.code_hash=? and l.expires>now() and l.chat_id is null and a.banned=false
              and l.paused=false and coalesce(p.blocked,0)=0
            """,chat,TelegramGateway.digest(arg));
        if(linked==0) return message(chat,CONNECT);
        long linkedOwner=db.queryForObject("select owner from telegram_links where chat_id=?",Long.class,chat);
        db.update("insert ignore into lily_preferences(owner) values(?)",linkedOwner);
        db.update("update lily_preferences set alert_revision=alert_revision+1 where owner=?",linkedOwner);
        var currentMonth=java.time.YearMonth.now(ReaderTime.zone(db,linkedOwner));
        db.update("update telegram_links set chat_year=?,last_report=? where chat_id=?",currentMonth.getYear()-1,currentMonth.minusMonths(1).toString(),chat);
        settings.event(linkedOwner,db.queryForObject("select slot from telegram_links where chat_id=?",Integer.class,chat),"Chat linked");
        db.update("insert into notifications(owner,message) values(?,'A new Telegram chat was connected. Review your connections in Settings.')",linkedOwner);
        db.update("insert into notifications(owner,message) select id,'A reader connected a Telegram chat.' from accounts where role='ADMIN' and id<>?",linkedOwner);
        db.update("update telegram_links set delivered=(select coalesce(max(id),0) from lily_inbox where owner=?),general_through=(select coalesce(max(id),0) from notifications where owner=?) where chat_id=?",linkedOwner,linkedOwner,chat);
        return welcome(chat,linkedOwner,"✨ You’re connected!\n");
      }
      return message(chat,CONNECT);
    }
    long owner = owners.getFirst();
    if(input!=null){
      var key=desk.key(owner,chat);
      return afterCommit(owner,chat,0,()->attachments.review(key,input));
    }
    window.active();
    int slot=db.queryForObject("select slot from telegram_links where chat_id=?",Integer.class,chat);
    db.update("update telegram_links set uses=uses+1,last_used=now() where chat_id=?",chat);
    String action=Set.of("/birthday","/start","/menu","/help","/admin","/alerts","/search","/find","/dex","/catalog","/catalogue","/lookup","/trending","/bookinfo","/foryou",
        "/progress","/status","/reread","/read","/undo","/cancel","/unlink","/save","/remove","/chapter","/plus","/confirm",
        "/backup","/backups","/dbstatus","/backupstatus","/library","/track","/tracking","/choose","/mark","/weekly","/month","/latest","/recent","/add","/pausechat").contains(command)?command:"Reading note";
    settings.event(owner,slot,command.equals("/export")?"/export":action);
    if(command.equals("/cancel"))desk.shelf.clear(desk.key(owner,chat));
    if(command.equals("/cancel")||command.equals("/export"))
      db.update("update telegram_links set export_nonce=null where chat_id=?",chat);
    if(command.equals("/export")){
      if(!Set.of("csv","json","txt").contains(arg))return buttons(chat,
        "📚 Take your library with you\nJSON · restorable personal backup\nCSV · spreadsheet\nTXT · reading list",
        List.of(List.of(tap("JSON","/export json"),tap("CSV","/export csv"),tap("TXT","/export txt"))));
      String secret=nonce();
      db.update("update telegram_links set export_nonce=?, export_type=?,export_until=timestampadd(minute,2,now()) where chat_id=?",
          TelegramGateway.digest(secret),arg,chat);
      return buttons(chat,"🔐 Send your "+arg.toUpperCase(Locale.ROOT)+" file to this Telegram cloud chat? It may include private notes or history. Confirm within two minutes.",
          List.of(List.of(tap("Send my file","/sendfile "+secret),tap("Cancel","/cancel"))));
    }
    if(command.equals("/sendfile")){
      String type=db.queryForObject("select export_type from telegram_links where chat_id=?",String.class,chat);
      if(db.update("update telegram_links set export_nonce=null where chat_id=? and export_nonce=? and export_until>now()",chat,TelegramGateway.digest(arg))!=1)
        return message(chat,"🔐 That request expired. Use /export to start again.");
      org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
        new org.springframework.transaction.support.TransactionSynchronization(){
          public void afterCommit(){Thread.startVirtualThread(()->deliver(owner,chat,type));}
        });
      return message(chat,"📦 Preparing your personal export…");
    }
    if(Set.of("/backup","/backupstatus","/backups","/dbstatus","/runbackup","/unlink").contains(command)){
      if(!admin(owner)){
        if(Set.of("/dbstatus","/backupstatus","/backups").contains(command)&&moderator(owner))
          return message(chat,menu.recovery.staffStatus(command));
        return message(chat,"🔒 Restricted to administrators or authorized staff. Manage your connections in Settings.");
      }
      if(!command.equals("/unlink"))return menu.backup(owner,chat,command,arg);
    }
    if(command.equals("/latest") && (arg.isBlank() || arg.startsWith("page:")))
      return menu.latest(owner,chat,arg);
    if(arg.isBlank() && Set.of("/progress","/search","/undo","/remove","/add","/find").contains(command))
      return message(chat,"📖 Try "+command+" Garden or "+command+" Solo Leveling."+
          (command.equals("/progress")?" See your place, next chapter and tracking options.":""));
    switch (command) {
      case "/why" -> {return arg.isBlank()?message(chat,"Try /why Garden or /why #42."):desk.why(owner,chat,arg);}
      case "/challenge" -> {return desk.shelf.challenge(owner,chat);}
      case "/put","/skipput" -> {return desk.shelf.confirm(desk.key(owner,chat),arg,command.equals("/put"));}
      case "/forgotten" -> {return desk.forgotten(owner,chat);}
      case "/mystery","/reveal" -> {return desk.mystery(owner,chat,command.equals("/reveal"));}
      case "/begin","/session" -> {return arg.isBlank()?message(chat,"Try /session Garden."):desk.session(owner,chat,arg,command.equals("/begin"));}
      case "/endsession" -> {desk.sessions.invalidate(desk.key(owner,chat));return message(chat,"Session ended. Your saved chapter is unchanged.");}
      case "/desk" -> {
        var rows=new ArrayList<List<Map<String,String>>>();
        rows.add(List.of(tap("Manage alerts","/alerts"),tap("Clear chat context","/lily")));
        rows.add(List.of(tap("Monthly challenge","/challenge")));
        if(admin(owner))rows.add(List.of(tap("Disconnect","/unlink")));
        rows.add(List.of(tap("Back","/start")));
        return buttons(chat,admin(owner)?"Reader settings":"Reader settings · Manage connections in Settings on the website.",rows);
      }
      case "/lily" -> {return desk.mode(owner,chat,false);}
      case "/batch","/discard" -> {return desk.apply(owner,chat,arg,command.equals("/batch"));}
      case "/professor" -> {
        if(arg.isBlank())return desk.mode(owner,chat,true);
        return afterCommit(owner,chat,messageId,()->desk.respond(owner,chat,arg,true));
      }
      case "/foru" -> {return sources.browse(chat,owner,"/foryou",arg);}
      case "/reread" -> {return reread(owner,chat,arg);}
      case "/status" -> {return status(owner,chat,arg);}
      case "/library","/tracking" -> {return menu.browse(owner,chat,command,arg);}
      case "/track" -> {return menu.track(owner,chat,arg);}
      case "/alert" -> {return menu.alerts(owner,chat,arg);}
      case "/newtitle" -> {
        boolean credit=arg.endsWith(" read");
        String token=arg.replaceFirst(" (baseline|read)$","");
        var draft=db.queryForMap("select pending_title,pending_label from telegram_links where chat_id=? and pending_title is not null and pending_code=? and pending_until>now()",chat,token);
        String title=(String)draft.get("pending_title"),label=(String)draft.get("pending_label");
        var existing=library.list(owner,Map.of("name",title,"size","8"));
        if(existing.total()!=0){clearNote(chat);return results(chat,existing,label);}
        long id=library.create(owner,new Library.Add(title,label,null,null,credit),"Telegram");
        clearNote(chat);
        return detail(chat,library.one(owner,id),"✨ Added and saved at chapter "+label+"!\n");
      }
      case "/birthday" -> {return message(chat,com.mangavault.common.Characters.lilyReply());}
      case "/help" -> {return guide(owner,chat,arg);}
      case "/start","/menu" -> { return welcome(chat,owner,""); }
      case "/find","/catalog","/catalogue" -> {
        return search.begin(owner,chat,arg,!command.equals("/find"),false);
      }
      case "/trending","/foryou","/bookinfo","/lookup","/dex" -> {
        boolean chart=sources.onlineChart(command,arg);
        if(!chart && !command.equals("/lookup") && !command.equals("/dex") &&
            !(command.equals("/bookinfo") && arg.startsWith("dex:")))return sources.browse(chat,owner,command,arg);
        return afterCommit(owner,chat,messageId,()->switch(command){
          case "/lookup" -> search.open(owner,chat,arg);
          case "/dex" -> search.begin(owner,chat,arg,false,true);
          default -> sources.browse(chat,owner,command,arg);
        });
      }
      case "/pausechat" -> {
        if(!admin(owner) || !arg.matches("[0-9]{1,18} [12] [0-9]{1,18}")) return message(chat,"🔒 Use /admin to check permissions.");
        String[] fields=arg.split(" ");
        long reader=Long.parseLong(fields[0]);
        int channel=Integer.parseInt(fields[1]);
        int changed=db.update("""
            update telegram_links l join accounts a on a.id=l.owner set l.paused=true
            where a.role in ('READER','MODERATOR') and l.owner=? and l.slot=? and unix_timestamp(l.connected)=?
            and l.chat_id is not null and l.paused=false
            """,reader,channel,Long.parseLong(fields[2]));
        if(changed==0) return message(chat,"That connection changed. Check the reader again.");
        settings.event(reader,channel,"Admin · pause");
        return message(chat,"⏸ Chat paused. Resume it in Admin → Telegram.");
      }
      case "/admin" -> {
        if(!admin(owner)) return message(chat,"🔒 This option is reserved for the administrator.");
        if(!arg.isBlank()) {
          var rows=new ArrayList<List<Map<String,String>>>();
          for(var link:db.queryForList("""
              select l.slot,l.owner,unix_timestamp(l.connected) since_at
              from telegram_links l join accounts a on a.id=l.owner
              where a.role in ('READER','MODERATOR') and a.username=? and l.chat_id is not null and not l.paused
              """,arg.replaceFirst("^@",""))) {
            rows.add(List.of(tap("Pause chat "+link.get("slot"),"/pausechat "+link.get("owner")+" "+link.get("slot")+" "+link.get("since_at"))));
          }
          if(rows.isEmpty()) return message(chat,"No active reader chats found for that username.");
          return buttons(chat,"Pause a connection for "+arg+"? The reader can resume it in Settings. Use the web panel to block access.",rows);
        }
        return message(chat,"📊 Library desk\nConnected chats · "+db.queryForObject("select count(*) from telegram_links where chat_id is not null",Integer.class)
          +"\nPaused · "+db.queryForObject("select count(*) from telegram_links where paused",Integer.class)
          +"\nActions today · "+db.queryForObject("select count(*) from lily_events where created>=from_unixtime(?)",Integer.class,ReaderTime.midnight(db,owner))
          +"\nFeeds with errors · "+releases.feedHealth()
          +"\nPause a connection with /admin username\nManage access · "+gateway.site+"/admin?tab=telegram");
      }
      case "/weekly","/week" -> {return message(chat,"📖 "+news.weekly(owner));}
      case "/month" -> {return message(chat,news.recap(owner,java.time.YearMonth.now(ReaderTime.zone(db,owner))));}
      case "/alerts" -> {return menu.alerts(owner,chat,"");}
      case "/save" -> {
        var draft=db.queryForMap("""
          select pending_id,pending_rev,pending_label from telegram_links where chat_id=? and pending_code=?
          and pending_until>now()
          """,chat,arg);
        long id=number(draft,"pending_id");
        var before=library.one(owner,id);
        String pending=(String)draft.get("pending_label");
        if(pending.equals("!drop")) throw new IllegalStateException();
        if("Dropped".equals(before.get("status"))) return frozen(chat,before);
        boolean undo=pending.equals("!undo");
        library.move(owner,new Library.Step(id,number(draft,"pending_rev"),undo?"undo":"set",undo?"":pending,null),"Telegram");
        clearNote(chat);
        var after=library.one(owner,id);
        return detail(chat,after,change(before,after));
      }
      case "/choose","/correct" -> {
        String[] args=arg.split(" ",2);
        if(args.length!=2) return message(chat,"Try /read Garden 21 or /help for examples.");
        return titleCommand(owner,chat,"/read","#"+args[0]+" "+args[1],command.equals("/correct"));
      }
      case "/unlink" -> {
        if(arg.isBlank()){
          String code="u"+nonce().substring(1);
          db.update("""
              update telegram_links set remove_entry=null,remove_revision=null,remove_nonce=?,
              remove_until=timestampadd(minute,2,now()) where owner=? and chat_id=?
              """,code,owner,chat);
          return buttons(chat,"Disconnect this chat? Your library and other connections will stay intact. Confirm within two minutes.",
              List.of(List.of(tap("Disconnect this chat","/unlink "+code),tap("Cancel","/cancel"))));
        }
        if(!arg.matches("u[a-f0-9]{31}") || db.update("""
            delete from telegram_links where owner=? and chat_id=? and remove_entry is null
            and remove_nonce=? and remove_until>now()
            """,owner,chat,arg)!=1) return message(chat,"That request expired. Use /unlink to start again.");
        return message(chat,"Disconnected from "+com.mangavault.common.Brand.NAME+".");
      }
      case "/recent" -> {
        return results(chat,library.list(owner,Map.of("recent","true","sort","Last read","size","8")));
      }
      case "/confirm" -> {
        var pending = db.queryForMap("""
            select remove_entry,remove_revision from telegram_links
            where chat_id=? and remove_entry is not null and remove_nonce=? and remove_until>now()
            """,chat,arg);
        library.remove(owner,number(pending,"remove_entry"),number(pending,"remove_revision"));
        clearRemoval(chat);
        return message(chat,"Title removed from your library.");
      }
      case "/dismiss" -> { return message(chat,"Menu closed."); }
      case "/cancel" -> {
        clearRemoval(chat);
        db.update("update telegram_links set backup_nonce=null,backup_until=null where chat_id=?",chat);
        clearNote(chat);
        return message(chat,"🌿 Cancelled. Your shelf is unchanged.");
      }
      case "/add" -> {
        if (arg.isBlank()) return message(chat,"Use /add followed by a title.");
        var typed=java.util.regex.Pattern.compile("(?i)^\\[(manga|manhwa|manhua|novel|oel|other)\\]\\s+(.+)$").matcher(arg);
        boolean specified=typed.matches();
        String name=specified?typed.group(2).trim():arg;
        String format=specified?typed.group(1).toLowerCase(Locale.ROOT):null;
        var existing = library.list(owner,Map.of("name",name,"size","8"));
        if (existing.rows().stream().anyMatch(e->exact(e,name))) return results(chat,existing);
        long id = library.create(owner,new Library.Add(name,"",null,format,false),"Telegram");
        return detail(chat,library.one(owner,id),"Added to your library.\n");
      }
      case "/plus", "/mark" -> {
        String[] step = arg.split(" ",3);
        if (step.length<2 || command.equals("/mark") && step.length!=3) return message(chat,"Try /read Garden 21 or /help for examples.");
        long id = Long.parseLong(step[0]);
        long revision = Long.parseLong(step[1]);
        var e=library.one(owner,id);
        if(number(e,"revision")!=revision) throw new IllegalStateException();
        String value=step.length==3 ? step[2] : "";
        if(command.equals("/plus")) {
          String current=(String)e.get("chapter");
          var position=current.isBlank()?java.math.BigDecimal.ZERO:Parser.number(current);
          if(position==null) return message(chat,"Use /read to enter your chapter label.");
          value=position.add(java.math.BigDecimal.ONE).toPlainString();
        }
        return preview(chat,e,value,false);
      }
      case "/progress", "/search", "/read", "/undo", "/chapter", "/latest", "/remove" -> {
        return titleCommand(owner,chat,command,arg,true,messageId);
      }
      default -> {
        if(!raw.startsWith("/")&&raw.lines().count()>1){
          var notes=raw.lines().filter(l->!l.isBlank()).map(LilyNotes::parse).toList();
          if(notes.stream().filter(Objects::nonNull).count()>1)return desk.preview(owner,chat,notes);
        }
        if(!raw.startsWith("/")&&Parser.key(raw).matches("^(?:please )?(find|open chapters for) .+"))
          return search.begin(owner,chat,raw.replaceFirst("(?i)^(?:please )?(find|open chapters for) ",""),false,false);
        String phrase=raw.strip().toLowerCase(Locale.ROOT)
            .replaceFirst("^আরও ([0-9]+) (?:অধ্যায় )?পড়েছি$","finished $1 more")
            .replaceFirst("^([0-9]+) (?:aur|और) (?:padhe|पढ़े)$","finished $1 more");
        if(phrase.matches("(?:i[’']m |i am )?starting .+"))
          return desk.session(owner,chat,raw.replaceFirst("(?i)^.*?starting +",""),false);
        if(phrase.matches("(?:i )?finished [1-9][0-9]{0,3} more(?: chapters?)?[.!]?")){
          var k=desk.key(owner,chat);
          var active=desk.sessions.getIfPresent(k);
          if(active==null)return message(chat,"Use /session with a title first.");
          var current=library.one(owner,active.id());
          if(number(current,"revision")!=active.revision())return message(chat,"That title changed. Check /progress before starting again.");
          var labels=desk.sequence(current);
          String next=LilyDesk.advance(active.chapter(),Integer.parseInt(phrase.replaceAll("[^0-9]","")),labels);
          if(next==null)return message(chat,"The chapter sequence is incomplete. Check the exact label with /read #"+active.id()+".");
          var card=preview(chat,current,next,false);
          if(labels.isEmpty())card.put("text","Estimated from whole numbers. Check before saving.\\n"+card.get("text"));
          return card;
        }
        if(phrase.matches("why (?:didn.t i|did i not) (?:get|receive) (?:an? )?(?:alert|update) for .+"))
          return desk.why(owner,chat,raw.replaceFirst("(?i)^.*? for +","").replaceFirst("[?]$",""));
        var note=LilyNotes.parse(raw);
        if(!raw.startsWith("/")&&raw.length()<=240&&(note==null||raw.matches("(?i)^only .*rated above .*"))&&desk.available(owner,false)){
          boolean invite=raw.matches("(?i)^(lily[, ]+)?ask moriarty.*");
          String q=raw.replaceFirst("(?i)^(lily[, ]+)?ask moriarty[,: ]*","");
          if(q.isBlank())return desk.mode(owner,chat,true);
          return afterCommit(owner,chat,messageId,()->desk.respond(owner,chat,q,invite));
        }
        if(note==null || raw.startsWith("/")) return message(chat,"I couldn’t identify a title and chapter. Try Garden 21 or /help for examples.");
        return titleCommand(owner,chat,"/read",note.title()+" "+note.label(),false);
      }
    }
  }

  boolean moderator(long id){
    return "MODERATOR".equals(db.queryForObject("select role from accounts where id=?",String.class,id));
  }

  // Provider I/O starts only after the update receipt commits and the account lock is released.
  private Map<String,Object> afterCommit(long owner,long chat,long messageId,
      java.util.function.Supplier<Map<String,Object>> work){
    org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
        new org.springframework.transaction.support.TransactionSynchronization(){
          public void afterCommit(){
            Thread.startVirtualThread(()->{
              Map<String,Object> card;
              if(!lookups.tryAcquire())card=message(chat,"Another search is running. Try again shortly.");
              else try{card=work.get();}
              catch(RuntimeException unavailable){card=message(chat,"This source is unavailable. Try again later.");}
              finally{lookups.release();}
              if(messageId>0){
                card.put("method","editMessageText");
                card.put("message_id",messageId);
              }
              news.send(owner,chat,card);
            });
          }
        });
    return Map.of();
  }

  boolean admin(long id) {
    return "ADMIN".equals(db.queryForObject("select role from accounts where id=?",String.class,id));
  }

  Map<String,Object> welcome(long chat,long id,String prefix) {
    return desk.dashboard(id,chat,prefix);
  }

  void clearNote(long chat) {
    db.update("update telegram_links set pending_title=null,pending_code=null,pending_label=null,pending_id=null,pending_rev=null,pending_until=null where chat_id=?",chat);
  }

  static int compareChapter(String label,String current){
    if(current.isBlank())return 1;
    String a=label.replaceFirst("[a-zA-Z]$",""),b=current.replaceFirst("[a-zA-Z]$","");
    var first=Parser.number(a);
    var second=Parser.number(b);
    if(first==null||second==null)return -1; // An unorderable bookmark also needs explicit correction.
    int order=first.compareTo(second);
    return order!=0?order:label.substring(a.length()).compareToIgnoreCase(current.substring(b.length()));
  }

  Map<String,Object> preview(long chat, Map<String,Object> row,String label,boolean explicit) {
    if("Dropped".equals(row.get("status"))) return frozen(chat,row);
    String token=nonce();
    if(!label.matches("[0-9]{1,18}(?:\\.[0-9]{1,12})?[A-Za-z]?")) return message(chat,"Try a chapter like 50 or 50.5.");
    clearRemoval(chat);
    String old=(String)row.get("chapter");
    int order=compareChapter(label,old);
    if(order<0&&!explicit){
      clearNote(chat);
      return message(chat,"🔖 "+name(row)+" · Your bookmark is at "+old+". I’ve left it there. To move back, use /read #"+row.get("id")+" "+label+".");
    }
    if(order==0) { clearNote(chat); return detail(chat,row,"📖 Already saved!\n"); }
    db.update("""
        update telegram_links set pending_title=null,pending_code=?,pending_id=?,pending_rev=?,pending_label=?,
        pending_until=timestampadd(minute,5,now()) where chat_id=?
        """,token,row.get("id"),row.get("revision"),label,chat);
    return buttons(chat,"📖 "+name(row)+" (#"+row.get("id")+")\n"+(old.isBlank()?"Unread":old)+" → "+label+
        (order<0?"\n⚠ This is an earlier or different chapter. Reduce your saved progress?":"\nSave this change? You have five minutes."),List.of(List.of(tap(order<0?"Move back":"✓ Save chapter","/save "+token),tap("Cancel","/cancel"))));
  }

  static String change(Map<String,Object> before,Map<String,Object> after) {
    String a=(String)before.get("chapter"), b=(String)after.get("chapter");
    String summary="✨ Saved! "+(a.isBlank()?"Unread":a)+" → "+b;
    if(Parser.number(a)!=null && Parser.number(b)!=null) {
      var diff=Parser.number(b).subtract(Parser.number(a));
      if(diff.signum()>0) summary+=" · "+diff.stripTrailingZeros().toPlainString()+
          (diff.compareTo(java.math.BigDecimal.ONE)==0?" chapter":" chapters")+" ahead. Nice work!";
    }
    return summary+"\n";
  }

  private void clearRemoval(long chat) {
    db.update("""
        update telegram_links set remove_entry=null,remove_revision=null,remove_nonce=null,
        remove_until=null where chat_id=?
        """,chat);
  }

  private Map<String,Object> titleCommand(long owner,long chat,String command,String arg,boolean explicit) {
    return titleCommand(owner,chat,command,arg,explicit,0);
  }
  private Map<String,Object> titleCommand(long owner,long chat,String command,String arg,boolean explicit,long messageId) {
    String label = "";
    if (command.equals("/chapter") && arg.isBlank())return message(chat,
        "Open a chapter with /chapter Garden 21. To record what you finished, use /read Garden 21.");
    if (command.equals("/read") || command.equals("/chapter")) {
      int space = arg.lastIndexOf(' ');
      if (space<1) return message(chat,"Use "+command+" followed by a title and chapter, for example "+command+" #42 50.");
      label = arg.substring(space+1);
      arg = arg.substring(0,space);
      if (!label.matches("[0-9]{1,18}(?:\\.[0-9]{1,12})?[A-Za-z]?"))
        return message(chat,"Use a chapter like 50, 50.5 or 50a.");
    }
    if (arg.isBlank()) return message(chat,"Try /read Garden 21 or /help for examples.");
    Map<String,Object> entry;
    if (arg.matches("#[0-9]+")) {
      entry = library.one(owner,Long.parseLong(arg.substring(1)));
    } else {
      var found = library.list(owner,Map.of("name",arg,"size","8","sort","Title"));
      if(command.equals("/read") && found.total()==0){
        if(arg.length()>500)return message(chat,"Please shorten the title and send the chapter again.");
        Parser.validate(arg,label);
        clearRemoval(chat);clearNote(chat);
        String code=nonce();
        db.update("update telegram_links set pending_title=?,pending_label=?,pending_code=?,pending_until=timestampadd(minute,5,now()) where chat_id=?",arg,label,code,chat);
        return buttons(chat,"🔎 Title not found in your library.\n"+arg+"\nChapter "+label+
            "\nAdd this title and save this chapter? Check both first, or send a correction.",List.of(List.of(tap("Save position only","/newtitle "+code)),List.of(tap("Read from start today","/newtitle "+code+" read"),tap("Cancel","/cancel"))));
      }
      boolean write = Set.of("/read","/undo","/remove").contains(command);
      if(found.total()>1 && Set.of("/chapter","/latest").contains(command)){
        var choices=new ArrayList<List<Map<String,String>>>();
        for(var match:found.rows()){
          String title=name(match);
          choices.add(List.of(tap(title.substring(0,Math.min(title.length(),55)),command+" #"+match.get("id")+(label.isEmpty()?"":" "+label))));
        }
        return buttons(chat,"Choose an edition"+(label.isEmpty()?" to check releases.":" for chapter "+label+"."),choices);
      }
      if (command.equals("/search") || found.total()!=1 || write && !exact(found.rows().getFirst(),arg))
        return results(chat,found,command.equals("/read")?label:"",explicit);
      entry = found.rows().getFirst();
    }
    long id = number(entry,"id"), revision = number(entry,"revision");
    String feed = (String)entry.get("feed");
    switch (command) {
      case "/read" -> { return preview(chat,entry,label,explicit); }
      case "/undo" -> {
        if("Dropped".equals(entry.get("status"))) return frozen(chat,entry);
        String previous=db.queryForObject("select previous from history where entry_id=? and undone=0 and source in ('manual','first','correction') order by id desc limit 1",String.class,id);
        String code=nonce();
        clearRemoval(chat);
        db.update("update telegram_links set pending_title=null,pending_code=?,pending_id=?,pending_rev=?,pending_label='!undo',pending_until=timestampadd(minute,5,now()) where chat_id=?",code,id,revision,chat);
        return buttons(chat,"↶ Undo the last change to "+name(entry)+"? Your progress will change from "+entry.get("chapter")+" to "+(previous==null||previous.isBlank()?"Unread":previous)+".",
          List.of(List.of(tap("Confirm undo","/save "+code),tap("Cancel","/cancel"))));
      }
      case "/remove" -> {
        clearNote(chat);
        String nonce = nonce();
        db.update("""
            update telegram_links set remove_entry=?,remove_revision=?,remove_nonce=?,
            remove_until=timestampadd(minute,2,now()) where chat_id=?
            """,id,revision,nonce,chat);
        return buttons(chat,"Permanently remove "+name(entry)+" (#"+id+") and its history? "
            +"Confirm within two minutes.",List.of(List.of(tap("Remove","/confirm "+nonce),tap("Cancel","/cancel"))));
      }
      case "/chapter" -> {
        String wanted=label;
        return afterCommit(owner,chat,messageId,()->sources.chapter(chat,entry,wanted,gateway.site));
      }
      case "/latest" -> {
        boolean queued = releases.requestCheck(feed);
        return detail(chat,entry,queued ? "Refresh requested. Showing saved releases.\n" : "");
      }
      default -> { return detail(chat,entry,""); }
    }
  }

  static long number(Map<String,Object> row,String key) {
    return ((Number)row.get(key)).longValue();
  }

  static boolean exact(Map<String,Object> e,String arg) {
    return Parser.key(arg).equals(Parser.key((String)e.get("title")))
        || Parser.key(arg).equals(Parser.key((String)e.get("canonical")));
  }

  static String name(Map<String,Object> e) {
    String title = Objects.toString(e.get("canonical"),(String)e.get("title"));
    return title+(e.get("format")==null ? "" : " · "+e.get("format"));
  }

  static String progress(Map<String,Object> e) {
    String current = Objects.toString(e.get("chapter"),"");
    String read = current.isBlank() ? "Unread" : "Read "+current;
    String listed = e.get("latest")==null ? "" : " · Latest listed "+e.get("latest");
    if (Boolean.TRUE.equals(e.get("catalogue_ahead")))
      return read+" · Catalogue total "+e.get("total")+listed;
    return read+(listed.isEmpty() ? " · Latest unknown" : listed);
  }

  private Map<String,Object> results(long chat,Library.Page matches) {
    return results(chat,matches,"");
  }
  private Map<String,Object> results(long chat,Library.Page matches,String label) {
    return results(chat,matches,label,false);
  }
  private Map<String,Object> results(long chat,Library.Page matches,String label,boolean explicit) {
    if (matches.total()==0) return message(chat,"🔎 I couldn’t find that on your shelf. Try a shorter title with /search.");
    var rows = new ArrayList<List<Map<String,String>>>();
    for (var e : matches.rows()) {
      String title = name(e);
      String key = "#"+e.get("id");
      rows.add(List.of(tap(key+" "+(title.length()>34 ? title.substring(0,33)+"…" : title)
          +" · "+Objects.toString(e.get("format"),"")+" · "+(Objects.toString(e.get("chapter"),"").isBlank()?"Unread":e.get("chapter")),label.isBlank()?"/progress "+key:(explicit?"/correct ":"/choose ")+e.get("id")+" "+label)));
    }
    String suffix = matches.total()>rows.size() ? " Refine your search for more matches." : "";
    if(!label.isBlank()) return buttons(chat,"📚 Which edition did you read? Choose one to review chapter "+label+"."+suffix,rows);
    return buttons(chat,"Choose a title to see progress. Use its number for updates, e.g. /read #42 50."+suffix,rows);
  }

  private Map<String,Object> frozen(long chat,Map<String,Object> entry) {
    return buttons(chat,"Dropped · Change status before updating chapters.",
        List.of(List.of(tap("Change status","/status #"+entry.get("id")))));
  }

  private record Search(long owner,long chat,String query,long until){}
  private final Map<String,Search> searches=Collections.synchronizedMap(new LinkedHashMap<String,Search>(){
    @Override protected boolean removeEldestEntry(Map.Entry<String,Search> e){return size()>256;}
  });

  private Map<String,Object> status(long owner,long chat,String arg) {
    if(arg.matches("confirm [a-f0-9]{32}")) {
      var pending=db.queryForMap("""
          select pending_id,pending_rev from telegram_links where chat_id=? and pending_code=?
          and pending_label='!drop' and pending_until>now() for update
          """,chat,arg.substring(8));
      var e=library.quick(owner,number(pending,"pending_id"),
          new Library.Quick(number(pending,"pending_rev"),"Dropped",null,null,true),"Telegram");
      clearNote(chat);
      return detail(chat,e,"Dropped · Saved in reading history.\n");
    }
    if(!arg.matches("#[0-9]+( [0-9]+ [0-6])?")) {
      String[] cursor=arg.matches("page:[0-9]{1,6}(:[a-f0-9]{32})?")?arg.split(":"):null;
      int page=cursor==null?0:Integer.parseInt(cursor[1]);
      String query=cursor==null?arg:"", suffix="";
      if(cursor!=null && cursor.length==3){
        var search=searches.get(cursor[2]);
        if(search==null || search.owner()!=owner || search.chat()!=chat || search.until()<System.currentTimeMillis())
          return message(chat,"Search expired. Send /status and the title again.");
        query=search.query();
        suffix=":"+cursor[2];
      }
      var found=library.list(owner,Map.of("name",query,"size","8","page",""+page,"sort","Title"));
      if(cursor==null && !query.isBlank() && found.total()>8){
        String key=UUID.randomUUID().toString().replace("-","");
        searches.put(key,new Search(owner,chat,query,System.currentTimeMillis()+900000));
        suffix=":"+key;
      }
      if(found.total()==0)return message(chat,"No matching library title. Try /status with a shorter name.");
      if(found.total()==1 && !found.rows().isEmpty()) arg="#"+found.rows().getFirst().get("id");
      else {
        var rows=new ArrayList<List<Map<String,String>>>();
        for(var entry:found.rows())
          rows.add(List.of(tap(LilyMenu.shortTitle(entry.get("title"))+" · "+Objects.toString(entry.get("format"),"#"+entry.get("id")),
              "/status #"+entry.get("id"))));
        var nav=new ArrayList<Map<String,String>>();
        if(page>0)nav.add(tap("← Previous","/status page:"+(page-1)+suffix));
        if((page+1)*8<found.total())nav.add(tap("Next →","/status page:"+(page+1)+suffix));
        if(!nav.isEmpty())rows.add(nav);
        rows.add(List.of(tap("Cancel","/dismiss")));
        return buttons(chat,"Choose a title · "+found.total()+" matches"+" · Page "+(page+1)+
            "\nOr send /status followed by a more specific name.",rows);
      }
    }
    String[] parts=arg.substring(1).split(" ");
    long id=Long.parseLong(parts[0]);
    var e=library.one(owner,id);
    long revision=number(e,"revision");
    if(parts.length==3) {
      if(revision!=Long.parseLong(parts[1]))throw new IllegalStateException();
      String next=Library.STATUSES.get(Integer.parseInt(parts[2]));
      if(next.equals(e.get("status")))return detail(chat,e,"Already "+next+".\n");
      String problem=Library.statusProblem(e,next);
      if(problem!=null)return message(chat,problem);
      if(next.equals("Dropped")) {
        String code=nonce();
        clearRemoval(chat);
        db.update("""
            update telegram_links set pending_title=null,pending_label='!drop',pending_id=?,pending_rev=?,
            pending_code=?,pending_until=timestampadd(minute,5,now()) where chat_id=?
            """,id,revision,code,chat);
        return buttons(chat,"Drop "+name(e)+"? This stays in your library and records Dropped in history. "
            +"Progress and alerts pause until you change status.",
            List.of(List.of(tap("Drop title","/status confirm "+code),tap("Cancel","/cancel"))));
      }
      return detail(chat,library.quick(owner,id,new Library.Quick(revision,next,null,null,false),"Telegram"),"Saved · "+next+"\n");
    }
    var rows=new ArrayList<List<Map<String,String>>>();
    var icons=List.of("◇","📖","✅","🕓","⏸","🚫","🔁");
    for(int i:List.of(1,2,3,4,6,5)){
      if(Library.statusProblem(e,Library.STATUSES.get(i))!=null)continue;
      if(rows.isEmpty()||rows.getLast().size()==2)rows.add(new ArrayList<>());
      rows.getLast().add(tap(icons.get(i)+" "+Library.STATUSES.get(i),"/status #"+id+" "+revision+" "+i));
    }
    rows.add(List.of(tap("Cancel","/dismiss")));
    return buttons(chat,name(e)+" · "+e.get("status")+"\nChoose your reading status.",rows);
  }

  private static String credit(java.math.BigDecimal n){
    return n==null?"?":n.stripTrailingZeros().toPlainString();
  }

  private static String reportLine(String day,String end,java.math.BigDecimal original){
    return (day.isBlank()?"Earlier":day)+" · "+end+" · "+credit(original)+" original";
  }

  private static Map<String,Object> reportOptions(long chat,com.mangavault.library.ReadingSequence.Ambiguous q,
      String prefix,String choice,boolean countOnly){
    var reports=q.reports();
    int page=choice.matches("page [1-9][0-9]{0,6}")?Integer.parseInt(choice.substring(5)):1;
    int first=Math.min(page-1,(reports.size()-1)/10)*10;
    var list=new StringBuilder(countOnly?"Choose a report to reduce. Position stays unchanged.":q.getMessage());
    for(int i=first;i<Math.min(first+10,reports.size());i++){
      var r=reports.get(i);
      list.append("\n").append(i+1).append(". ").append(reportLine(r.day(),r.end(),r.original()))
          .append(" · ").append(r.maximum()).append(" active");
    }
    if(first>0)list.append("\nPrevious · ").append(prefix).append("page ").append(first/10);
    if(first+10<reports.size())list.append("\nNext · ").append(prefix).append("page ").append(first/10+2);
    return message(chat,list+"\nUnsure? Check the report date and chapter first. No credits changed.\n"
        +prefix+"report number / count remaining");
  }

  private record Review(String summary,List<String> lines,String stamp) {}

  private static Review review(com.mangavault.library.ReadingSequence.Ambiguous q,int index,int remaining,boolean countOnly){
    var changes=new ArrayList<>(q.fixed());
    for(int i=0;i<=index;i++){
      if(countOnly&&i!=index)continue;
      var r=q.reports().get(i);
      changes.add(new com.mangavault.library.ReadingSequence.Effect(r.day(),r.end(),r.original(),
          java.math.BigDecimal.valueOf(r.maximum()),java.math.BigDecimal.valueOf(i==index?remaining:0)));
    }
    var loss=java.math.BigDecimal.ZERO;
    var daily=new TreeMap<String,java.math.BigDecimal>();
    var lines=new ArrayList<String>();
    for(var r:changes){
      var change=r.before().subtract(r.after());
      loss=loss.add(change);
      if(!r.day().isBlank())daily.merge(r.day(),change,java.math.BigDecimal::add);
      lines.add(reportLine(r.day(),r.end(),r.original())+" · "+credit(r.before())+" → "+credit(r.after())+" active");
    }
    daily.forEach((day,amount)->{
      var before=q.daily().get(day);
      lines.add(day+" total · "+credit(before)+" → "+credit(before.subtract(amount)));
    });
    String summary="Pass · "+credit(q.total())+" → "+credit(q.total().subtract(loss))+
        "\nLifetime · "+credit(q.lifetime())+" → "+credit(q.lifetime().subtract(loss))+
        (countOnly?"\nPosition and coverage unchanged.":"")+" Other reports unchanged.";
    String stamp=UUID.nameUUIDFromBytes((q.reports().get(index).id()+summary+lines)
        .getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString().substring(0,8);
    return new Review(summary,lines,stamp);
  }

  private static Map<String,Object> preview(long chat,Review review,String base,String suffix){
    var lines=review.lines();
    int page=suffix.matches("page [1-9][0-9]{0,6}")?Integer.parseInt(suffix.substring(5)):1;
    int first=Math.min(page-1,(lines.size()-1)/10)*10;
    String apply=base+" / apply "+review.stamp();
    String text="Review correction\n"+review.summary()+"\n"+String.join("\n",lines.subList(first,Math.min(first+10,lines.size())));
    if(first>0)text+="\nPrevious · "+base+" / page "+first/10;
    if(first+10<lines.size())text+="\nNext · "+base+" / page "+(first/10+2);
    if(apply.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>64)
      return message(chat,text+"\nApply with "+apply);
    return buttons(chat,text,List.of(List.of(tap("Apply correction",apply))));
  }

  private Map<String,Object> reread(long owner,long chat,String arg) {
    String[] parts=arg.split(" ",3);
    if(!parts[0].matches("#[0-9]{1,17}(@[0-9]{1,17})?"))
      return message(chat,"Choose a title in /library, then tap Reread.");
    String[] key=parts[0].substring(1).split("@");
    long id=Long.parseLong(key[0]);
    var entry=library.one(owner,id);
    long revision=number(entry,"revision");
    String cmd="/reread #"+id+"@"+revision+" ";
    var open=reading.passes(owner,id).stream().filter(p->p.get("open_slot")!=null).findFirst();
    String action=parts.length>1?parts[1]:"";
    String value=parts.length>2?parts[2]:"";
    if(!action.isEmpty()){
      if(key.length!=2 || revision!=Long.parseLong(key[1]))
        return detail(chat,entry,"Your title changed. Open the controls again.\n");
      if(action.equals("report")){
        String[] fields=value.split(" / ",2);
        if(fields.length!=2||!fields[1].matches("[1-9][0-9]{0,8}"))
          return message(chat,"Enter the last chapter and how many you read, e.g. "+cmd+"report 158 / 58");
        library.move(owner,new Library.Step(id,revision,"report",fields[0],Integer.parseInt(fields[1])),"Telegram");
      }else if(action.equals("boundary"))
        library.move(owner,new Library.Step(id,revision,"boundary",value,null),"Telegram");
      else if(action.equals("undo-fix"))
        library.move(owner,new Library.Step(id,revision,"undo",null,null),"Telegram");
      else if(action.equals("counts")||action.equals("recounts")||
              (action.equals("fix")||action.equals("correct"))&&!value.isBlank()){
        boolean countOnly=action.equals("counts")||action.equals("recounts");
        boolean ordinary=action.equals("fix")||action.equals("counts");
        if(!ordinary&&(open.isEmpty()||!"active".equals(open.get().get("phase"))))
          return detail(chat,entry,"No active pass.\n");
        String session=ordinary?null:(String)open.get().get("uid");
        String[] fields=value.split(" / ",2);
        Object current=ordinary?entry.get("chapter"):open.get().get("current_label");
        String destination=countOnly?null:fields[0];
        if(!countOnly&&Objects.equals(current,Parser.clean(destination)))return message(chat,"Already at that position.");
        var question=countOnly?library.countOptions(owner,id,revision,session):
            library.clarification(owner,id,revision,session,destination);
        if(countOnly&&question==null)return message(chat,"No adjustable reader reports in this pass.");
        Integer retained=null;
        String reportId=null;
        Review impact=null;
        if(question!=null){
          var reports=question.reports();
          String prefix=cmd+action+" "+(countOnly?"":destination+" / ");
          String choice=countOnly?value:fields.length==2?fields[1]:"";
          boolean single=!countOnly&&reports.size()==1&&question.fixed().isEmpty();
          if(single){
            var r=reports.getFirst();
            if(!choice.matches("[0-9]{1,9}")||Integer.parseInt(choice)>r.maximum())
              return message(chat,reportLine(r.day(),r.end(),r.original())+" · "+r.maximum()+" active\n"
                  +question.getMessage()+"\n"+prefix+"count");
            retained=Integer.valueOf(choice);
            impact=review(question,0,retained,false);
          }else{
            String[] pair=choice.split(" / ",3);
            if(pair.length<2||!pair[0].matches("[1-9][0-9]{0,7}")||!pair[1].matches("[0-9]{1,9}"))
              return reportOptions(chat,question,prefix,choice,countOnly);
            int selected=Integer.parseInt(pair[0])-1;
            retained=Integer.valueOf(pair[1]);
            if(selected>=reports.size()||retained>reports.get(selected).maximum()-(countOnly?1:0))
              return reportOptions(chat,question,prefix,choice,countOnly);
            reportId=reports.get(selected).id();
            impact=review(question,selected,retained,countOnly);
            String suffix=pair.length==3?pair[2]:"";
            if(!suffix.equals("apply "+impact.stamp()))return preview(chat,impact,prefix+pair[0]+" / "+retained,suffix);
          }
        }else if(fields.length>1)return message(chat,"Use "+cmd+action+" "+fields[0]+" without a count.");
        if(ordinary)library.move(owner,new Library.Step(id,revision,countOnly?"reduce":"correct",destination,retained,reportId),"Telegram");
        else reading.apply(owner,id,new com.mangavault.library.Reading.Command(revision,
            countOnly?"reduce":retained==null?"correct":"retain",session,destination,Objects.toString(retained,""),
            false,false,UUID.randomUUID().toString(),reportId),"Telegram");
        return buttons(chat,(countOnly?"Report corrected.":"Position corrected.")+(impact==null?"":"\n"+impact.summary()),
            List.of(List.of(tap("Undo", "/reread #"+id+"@"+number(library.one(owner,id),"revision")+" "+(ordinary?"undo-fix":"undo")))));
      }else {
        boolean start=action.equals("start")||action.equals("begin");
        String[] bounds=value.split(" / ",2);
        if(start && !Library.started(entry))return message(chat,"Save reading progress before starting a reread.");
        if(start && bounds.length!=2) return message(chat,"Use "+cmd+"start 0 / 200");
        if(!start && open.isEmpty()) return detail(chat,entry,"No open pass.\n");
        boolean counted=action.equals("read")&&bounds.length==2;
        reading.apply(owner,id,new com.mangavault.library.Reading.Command(revision,start?"start":counted?"report":action,
            open.map(p->(String)p.get("uid")).orElse(null),bounds[0],start||counted?bounds[1]:value,
            action.equals("begin"),start || "confirm".equals(value),UUID.randomUUID().toString()),"Telegram");
      }
      return reread(owner,chat,"#"+id);
    }
    String info=name(entry)+" · Ordinary "+Objects.toString(entry.get("chapter"),"")+
        "\nLog reading today · last chapter / chapters read\n"+cmd+"report 158 / 58"+
        "\nFix ordinary position without activity\n"+cmd+"fix 20";
    var rows=new ArrayList<List<Map<String,String>>>();
    if(Library.started(entry))rows.add(List.of(tap("Fix a reported count",cmd+"counts")));
    if(open.isEmpty()&&!Library.started(entry)) info+="\nSave reading progress before starting a reread.\nOptional first chapter · "+cmd+"boundary 20";
    else if(open.isEmpty()) info+="\nStart a passage\n"+cmd+"start 50 / 200"+
        "\nConfirm this edition’s beginning and endpoint for a full pass\n"+cmd+"begin 0 / 200";
    else {
      var p=open.get();
      info+="\nReread · "+p.get("current_label")+" / "+p.get("target")+" · "+p.get("phase");
      if("active".equals(p.get("phase"))){
        info+="\nUpdate · "+cmd+"read 75\nFix without activity · "+cmd+"correct 70\nExtend · "+cmd+"extend 210";
        rows.add(List.of(tap("Fix a reread count",cmd+"recounts")));
        rows.add(List.of(tap("Pause",cmd+"pause"),tap("Undo reread update",cmd+"undo")));
        if(Boolean.TRUE.equals(p.get("eligible")) && Boolean.TRUE.equals(p.get("full_pass")))
          rows.add(List.of(tap("Confirm full pass",cmd+"full confirm")));
      } else rows.add(List.of(tap("Resume",cmd+"resume")));
      rows.add(List.of(tap("Confirm partial",cmd+"partial confirm"),tap("Abandon pass",cmd+"abandon confirm")));
    }
    rows.add(List.of(tap("Back to title","/progress #"+id)));
    return buttons(chat,info,rows);
  }

  private Map<String,Object> detail(long chat,Map<String,Object> e,String prefix) {
    String key = "#"+e.get("id");
    var rows = new ArrayList<List<Map<String,String>>>();
    var actions = new ArrayList<Map<String,String>>();
    String current = Objects.toString(e.get("chapter"),"");
    boolean dropped="Dropped".equals(e.get("status"));
    actions.add(tap("Status · "+e.get("status"),"/status "+key));
    if (!dropped && (current.isEmpty() || Parser.number(current)!=null))
      actions.add(tap("+1 chapter","/plus "+e.get("id")+" "+e.get("revision")));
    actions.add(tap("Refresh","/progress "+key));
    rows.add(actions);
    String hint="";
    if(!dropped) rows.add(List.of(tap("Reread · Fix a mistake","/reread "+key)));
    String pass=reading.passes(number(e,"owner"),number(e,"id")).stream().filter(p->p.get("open_slot")!=null)
        .map(p->"\nReread · "+p.get("current_label")+" / "+p.get("target")+" · "+p.get("phase")).findFirst().orElse("");
    String latest=Objects.toString(e.get("latest"),"");
    if(Parser.number(current)!=null && Parser.number(latest)!=null) {
      var gap=Parser.number(latest).subtract(Parser.number(current));
      hint=gap.signum()==0?"\n✅ Caught up with this source.":gap.signum()<0?"\nYour source is behind your saved place.":
          "\nChapter gap · "+gap.stripTrailingZeros().toPlainString();
      if(gap.compareTo(java.math.BigDecimal.ONE)>=0) {
        String next=Parser.number(current).add(java.math.BigDecimal.ONE).stripTrailingZeros().toPlainString();
        rows.add(List.of(tap("Open chapter "+next,"/chapter "+key+" "+next)));
      }
    }
    long stamp=db.queryForObject("select coalesce(max(alert_revision),0) from lily_preferences where owner=?",Long.class,e.get("owner"));
    rows.add(List.of(tap("Check releases","/latest "+key),tap("Custom tracking","/track "+e.get("id")+"@"+stamp)));
    rows.add(List.of(tap("Why these alerts?","/why "+key),tap("Reading session","/session "+key)));
    if (gateway.site.startsWith("https://"))
      rows.add(List.of(Map.of("text","Open in "+com.mangavault.common.Brand.NAME,"url",gateway.site+"/title/"+e.get("id"))));
    return buttons(chat,prefix+name(e)+" ("+key+")\n"+progress(e)+pass+hint+(dropped?"\nProgress and alerts paused. Change status to continue.":"\n\nUpdate with /read "+key+" followed by a chapter."),rows);
  }
}
