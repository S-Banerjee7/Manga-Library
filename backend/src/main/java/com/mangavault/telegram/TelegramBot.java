package com.mangavault.telegram;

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
  final Releases releases;
  final WorkWindow window;
  final TelegramGateway gateway;

  static final String HELP = """
      /search title — find library entries
      /progress title — your chapter and latest listed
      /recent — recently read
      /latest title — check the index and queue a refresh
      /chapter title 50 — open a linked chapter
      /read title 50 — save your position
      /undo title — undo a progress change
      /add title — add a library entry
      /remove title — review before deleting
      /unlink — disconnect Telegram

      Use a title or its number, for example /read #42 50.5""";
  static final String CONNECT = "In MangaVault, open Settings → Telegram → Connect Telegram. "
      + "Open the private link and tap Start within 5 minutes.";

  @Transactional
  public String issue(long account) {
    db.queryForObject("select id from accounts where id=? and banned=false for update",Long.class,account);
    if (!db.queryForList("select owner from telegram_links where owner=? and chat_id is not null",account).isEmpty())
      throw new IllegalArgumentException("Disconnect the current chat first.");
    String code = nonce();
    db.update("""
        insert into telegram_links(owner,code_hash,expires) values(?,?,timestampadd(minute,5,now())) as n
        on duplicate key update code_hash=n.code_hash,expires=n.expires
        """,account,TelegramGateway.digest(code));
    return code;
  }

  static String nonce() {
    return UUID.randomUUID().toString().replace("-","");
  }

  static Map<String,Object> message(long chat, String text) {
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

  static Map<String,Object> buttons(long chat,String text,List<List<Map<String,String>>> rows) {
    var reply = message(chat,text);
    if (!rows.isEmpty()) reply.put("reply_markup",Map.of("inline_keyboard",rows));
    return reply;
  }

  // The receipt and the command share a transaction, including history and undo.
  @Transactional
  public Map<String,Object> handle(long bot,long update,long chat,String raw) {
    if (db.update("insert ignore into telegram_updates(bot_id,update_id) values(?,?)",bot,update)==0)
      return Map.of();
    db.update("delete from telegram_updates where received<timestampadd(day,-3,now()) limit 20");
    String[] parts = Parser.clean(raw).split(" ",2);
    String command = parts[0].split("@",2)[0].toLowerCase(Locale.ROOT);
    String arg = parts.length>1 ? parts[1] : "";
    var owners = db.queryForList("""
        select l.owner from telegram_links l join accounts a on a.id=l.owner
        where l.chat_id=? and a.banned=false for update
        """,Long.class,chat);
    if (owners.isEmpty()) {
      if ((command.equals("/start") || command.equals("/link")) && arg.matches("[0-9a-f]{32}")) {
        int linked = db.update("""
            update telegram_links l join accounts a on a.id=l.owner
            set l.chat_id=?,l.code_hash=null,l.expires=null
            where l.code_hash=? and l.expires>now() and l.chat_id is null and a.banned=false
            """,chat,TelegramGateway.digest(arg));
        return message(chat,linked==1 ? "MangaVault connected.\n\n"+HELP : "Link expired or already used. "+CONNECT);
      }
      return message(chat,CONNECT);
    }
    long owner = owners.getFirst();
    window.active();
    switch (command) {
      case "/unlink" -> {
        db.update("delete from telegram_links where owner=?",owner);
        return message(chat,"Disconnected from MangaVault.");
      }
      case "/recent" -> {
        return results(chat,library.list(owner,Map.of("recent","true","sort","Last read","size","8")));
      }
      case "/confirm" -> {
        var pending = db.queryForMap("""
            select remove_entry,remove_revision from telegram_links
            where owner=? and remove_nonce=? and remove_until>now()
            """,owner,arg);
        library.remove(owner,number(pending,"remove_entry"),number(pending,"remove_revision"));
        clearRemoval(owner);
        return message(chat,"Title removed from your library.");
      }
      case "/cancel" -> {
        clearRemoval(owner);
        return message(chat,"Removal cancelled.");
      }
      case "/add" -> {
        if (arg.isBlank()) return message(chat,"Use /add followed by a title.");
        var existing = library.list(owner,Map.of("name",arg,"size","8"));
        if (existing.rows().stream().anyMatch(e->exact(e,arg))) return results(chat,existing);
        long id = library.add(owner,new Library.Add(arg,"",null));
        return detail(chat,library.one(owner,id),"Added to your library.\n");
      }
      case "/plus", "/mark" -> {
        String[] step = arg.split(" ",3);
        if (step.length<2 || command.equals("/mark") && step.length!=3) return message(chat,HELP);
        long id = Long.parseLong(step[0]);
        long revision = Long.parseLong(step[1]);
        var move = command.equals("/plus")
            ? new Library.Step(id,revision,"add",null,1)
            : new Library.Step(id,revision,"set",step[2],null);
        library.move(owner,move);
        return detail(chat,library.one(owner,id),"Progress saved.\n");
      }
      case "/progress", "/search", "/read", "/undo", "/chapter", "/latest", "/remove" -> {
        return titleCommand(owner,chat,command,arg);
      }
      default -> { return message(chat,HELP); }
    }
  }

  private void clearRemoval(long owner) {
    db.update("""
        update telegram_links set remove_entry=null,remove_revision=null,remove_nonce=null,
        remove_until=null where owner=?
        """,owner);
  }

  private Map<String,Object> titleCommand(long owner,long chat,String command,String arg) {
    String label = "";
    if (command.equals("/read") || command.equals("/chapter")) {
      int space = arg.lastIndexOf(' ');
      if (space<1) return message(chat,"Use "+command+" followed by a title and chapter, for example "+command+" #42 50.");
      label = arg.substring(space+1);
      arg = arg.substring(0,space);
      if (!label.matches("[0-9]{1,18}(?:\\.[0-9]{1,12})?[A-Za-z]?"))
        return message(chat,"Use a chapter like 50, 50.5 or 50a.");
    }
    if (arg.isBlank()) return message(chat,HELP);
    Map<String,Object> entry;
    if (arg.matches("#[0-9]+")) {
      entry = library.one(owner,Long.parseLong(arg.substring(1)));
    } else {
      var found = library.list(owner,Map.of("name",arg,"size","8","sort","Title"));
      boolean write = Set.of("/read","/undo","/remove").contains(command);
      if (command.equals("/search") || found.total()!=1 || write && !exact(found.rows().getFirst(),arg))
        return results(chat,found);
      entry = found.rows().getFirst();
    }
    long id = number(entry,"id"), revision = number(entry,"revision");
    String feed = (String)entry.get("feed");
    switch (command) {
      case "/read", "/undo" -> {
        String action = command.equals("/read") ? "set" : "undo";
        library.move(owner,new Library.Step(id,revision,action,label,null));
        return detail(chat,library.one(owner,id),"Progress saved.\n");
      }
      case "/remove" -> {
        String nonce = nonce();
        db.update("""
            update telegram_links set remove_entry=?,remove_revision=?,remove_nonce=?,
            remove_until=timestampadd(minute,2,now()) where owner=?
            """,id,revision,nonce,owner);
        return buttons(chat,"Permanently remove "+name(entry)+" (#"+id+") and its history? "
            +"Confirm within two minutes.",List.of(List.of(tap("Remove","/confirm "+nonce),tap("Cancel","/cancel"))));
      }
      case "/chapter" -> {
        String url = releases.reader(entry,label);
        if (url==null) return detail(chat,entry,"No saved link for chapter "+label+". Check the title page for more sources.\n");
        return buttons(chat,name(entry)+" · Ch. "+label,List.of(
            List.of(Map.of("text","Open chapter "+label,"url",url)),
            List.of(tap("Mark as read","/mark "+id+" "+revision+" "+label))));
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
    String read = "Read "+(current.isBlank() ? "—" : current);
    String listed = e.get("latest")==null ? "" : " · Latest listed "+e.get("latest");
    if (Boolean.TRUE.equals(e.get("catalogue_ahead")))
      return read+" · Catalogue total "+e.get("total")+listed;
    return read+(listed.isEmpty() ? " · Latest unknown" : listed);
  }

  private Map<String,Object> results(long chat,Library.Page matches) {
    if (matches.total()==0) return message(chat,"No matching library entries.");
    var rows = new ArrayList<List<Map<String,String>>>();
    for (var e : matches.rows()) {
      String title = name(e);
      String key = "#"+e.get("id");
      rows.add(List.of(tap(key+" "+(title.length()>34 ? title.substring(0,33)+"…" : title)
          +" · "+Objects.toString(e.get("chapter"),""),"/progress "+key)));
    }
    String suffix = matches.total()>rows.size() ? " Refine your search for more matches." : "";
    return buttons(chat,"Choose a title to see progress. Use its number for updates, e.g. /read #42 50."+suffix,rows);
  }

  private Map<String,Object> detail(long chat,Map<String,Object> e,String prefix) {
    String key = "#"+e.get("id");
    var rows = new ArrayList<List<Map<String,String>>>();
    var actions = new ArrayList<Map<String,String>>();
    String current = Objects.toString(e.get("chapter"),"");
    if (current.isEmpty() || Parser.number(current)!=null)
      actions.add(tap("+1 chapter","/plus "+e.get("id")+" "+e.get("revision")));
    actions.add(tap("Refresh","/progress "+key));
    rows.add(actions);
    if (gateway.site.startsWith("https://"))
      rows.add(List.of(Map.of("text","Open in MangaVault","url",gateway.site+"/title/"+e.get("id"))));
    return buttons(chat,prefix+name(e)+" ("+key+")\n"+progress(e)+"\n\nSet with /read "+key+" 50",rows);
  }
}
