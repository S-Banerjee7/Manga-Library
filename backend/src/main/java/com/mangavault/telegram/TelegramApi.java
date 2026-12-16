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
    var links = db.queryForList(
        "select chat_id from telegram_links where owner=? and chat_id is not null",
        Long.class, owner.id());
    return Map.of("state", gateway.state, "bot", Objects.toString(gateway.username, ""),
        "linked", !links.isEmpty());
  }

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
    if (number < 0 || chat <= 0 || chat != sender.path("id").asLong(0)
        || sender.path("is_bot").asBoolean(false)
        || !"private".equals(message.path("chat").path("type").asString(""))
        || text.isEmpty() || text.length()>600) return ResponseEntity.ok().build();
    Map<String,Object> reply;
    try {
      reply = bot.handle(gateway.botId,number,chat,text);
    } catch (EmptyResultDataAccessException | IllegalStateException ex) {
      reply = TelegramBot.message(chat,"That entry changed or is unavailable. Check /progress again.");
    } catch (DuplicateKeyException ex) {
      reply = TelegramBot.message(chat,"Already linked or saved. Check /search or Settings.");
    } catch (IllegalArgumentException ex) {
      reply = TelegramBot.message(chat,"Check the title and chapter. Send /help for examples.");
    }
    if (tap) gateway.acknowledge(callback.path("id").asString(""));
    return ResponseEntity.ok(reply);
  }
}
