package com.mangavault.telegram;

import com.mangavault.auth.Owner;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/telegram")
@RequiredArgsConstructor
class TelegramApi {
  final TelegramGateway gateway;
  final TelegramBot bot;
  final Owner owner;
  final JdbcTemplate db;

  @GetMapping
  Map<String,Object> status() {
    return settings.state(owner.id());
  }

  final LilySettings settings;

  @PostMapping("/link")
  Map<String,String> link() {
    if (gateway.username == null) throw new IllegalArgumentException("Telegram is still offline.");
    String code = bot.issue(owner.id());
    return Map.of("url","https://t.me/"+gateway.username+"?start="+code, "code",code);
  }

  @DeleteMapping("/link")
  void disconnect() {
    db.update("delete from telegram_links where owner=?",owner.id());
  }

  @PostMapping("/webhook")
  ResponseEntity<?> receive(
      @RequestHeader(value="X-Telegram-Bot-Api-Secret-Token",required=false) String secret,
      @RequestBody JsonNode update) {
    if (!gateway.accepts(secret)) return ResponseEntity.status(403).build();
    var callback = update.path("callback_query");
    boolean tap = callback.isObject();
    var message = tap ? callback.path("message") : update.path("message");
    var sender = (tap ? callback : message).path("from");
    long chat = message.path("chat").path("id").asLong(0);
    long number = update.path("update_id").asLong(-1);
    String text = (tap ? callback.path("data") : message.path("text")).asString("").strip();
    if (!tap) {
      String caption=message.path("caption").asString("");
      String file=message.path("document").path("file_name").asString("");
      if(text.isEmpty()) text=caption.isBlank()?file:caption;
      if(!file.isBlank() && LilyNotes.parse(text)==null) text=file;
      if((message.has("forward_origin") || !file.isBlank() || !caption.isBlank())
          && com.mangavault.importer.Parser.clean(text).startsWith("/")) text="/start";
      if(text.isBlank()) text="/start";
    }
    if (number < 0 || chat <= 0 || chat != sender.path("id").asLong(0)
        || sender.path("is_bot").asBoolean(false)
        || !"private".equals(message.path("chat").path("type").asString(""))
        || text.isEmpty() || text.length()>4096) return ResponseEntity.ok().build();
    Map<String,Object> reply;
    try {
      reply = tap&&text.startsWith("/trending ")
          ?bot.handle(gateway.botId,number,chat,text,message.path("message_id").asLong(0))
          :bot.handle(gateway.botId,number,chat,text);
    } catch (EmptyResultDataAccessException | IllegalStateException ex) {
      reply = TelegramBot.message(chat,"That entry changed or is unavailable. Check /progress again.");
    } catch (DuplicateKeyException ex) {
      reply = TelegramBot.message(chat,TelegramBot.CONNECT);
    } catch (IllegalArgumentException ex) {
      reply = TelegramBot.message(chat,"Check the title and chapter. Send /help for examples.");
    }
    if (tap) {
      gateway.acknowledge(callback.path("id").asString(""));
      long messageId=message.path("message_id").asLong(0);
      boolean close = text.equals("/cancel") || text.equals("/dismiss");
      if(messageId>0 && reply.containsKey("text") && (close || text.startsWith("/status ") ||
          reply.containsKey("reply_markup") &&
          text.matches("/(?:(?:library|tracking) [0-9]{1,6}|latest page:[0-9]{1,6}|trending(?: [a-z]+(?: [0-9]+)?(?: local)?)?|foryou [0-9]+)"))){
        reply.put("method","editMessageText");
        reply.put("message_id",messageId);
      }
    }
    return ResponseEntity.ok(reply);
  }
}
