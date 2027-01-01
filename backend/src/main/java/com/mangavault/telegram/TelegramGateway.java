package com.mangavault.telegram;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
class TelegramGateway {
  private final ObjectMapper mapper;
  private final String token;
  private final String secret;
  private final HttpClient http;
  final String site;
  final long botId;
  volatile String username;
  volatile String state;

  TelegramGateway(ObjectMapper mapper,
      @Value("${TELEGRAM_BOT_TOKEN:}") String raw,
      @Value("${TELEGRAM_PUBLIC_URL:${RENDER_EXTERNAL_URL:}}") String origin) {
    this.mapper = mapper;
    token = raw.strip();
    site = origin.strip().replaceFirst("/+$", "");
    secret = digest("MangaVault Telegram webhook v1\n" + token);
    boolean valid = token.matches("[0-9]{1,17}:[A-Za-z0-9_-]{20,}");
    botId = valid ? Long.parseLong(token.split(":")[0]) : 0;
    state = token.isEmpty() ? "disabled" : !valid ? "invalid_token"
        : !site.matches("https://[a-zA-Z0-9.-]+") ? "invalid_url" : "connecting";
    http = state.equals("connecting") ? HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4)).build() : null;
  }

  static String digest(String text) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  boolean accepts(String header) {
    return http != null && header != null && MessageDigest.isEqual(
        secret.getBytes(StandardCharsets.UTF_8), header.getBytes(StandardCharsets.UTF_8));
  }

  @Scheduled(initialDelay = 2000, fixedDelay = 120000)
  void register() {
    if (http == null || username != null) return;
    try {
      String name = call("getMe", Map.of()).path("username").asString("");
      if (!name.matches("[a-zA-Z0-9_]+")) throw new IllegalStateException();
      call("setWebhook", Map.of("url", site + "/api/telegram/webhook",
          "secret_token", secret, "max_connections", 1,
          "allowed_updates", List.of("message", "callback_query")));
      username = name;
      org.slf4j.LoggerFactory.getLogger(TelegramGateway.class).info("Telegram webhook registered for @{}",name);
      state = "ready";
    } catch (RuntimeException ex) {
      // Provider exceptions can include the request URL and bot token.
      state = "retrying";
    }
  }

  static final class Refused extends IllegalStateException {
    final int status;
    Refused(int status){this.status=status;}
  }
  com.mangavault.auth.Mail.Result reading(Map<String,Object> body){
    if(username==null)return com.mangavault.auth.Mail.Result.Retry;
    try{call("sendMessage",body);return com.mangavault.auth.Mail.Result.Accepted;}
    catch(Refused ex){return ex.status==429?com.mangavault.auth.Mail.Result.Retry:com.mangavault.auth.Mail.Result.Rejected;}
    catch(RuntimeException ambiguous){return com.mangavault.auth.Mail.Result.Uncertain;}
  }
  boolean send(Map<String,Object> message) {
    if(username==null) return false;
    try {
      var body=new HashMap<>(message);
      body.remove("method");
      call("editMessageText".equals(message.get("method"))?"editMessageText":"sendMessage",body);
      return true;
    } catch(RuntimeException ex) { return false; }
  }

  boolean document(long chat,String type,byte[] content){
    if(username==null||content.length>8*1024*1024)return false;
    String boundary="Glyph"+UUID.randomUUID().toString().replace("-","");
    String prefix="--"+boundary+"\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n"+chat+
      "\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"protect_content\"\r\n\r\ntrue"+
      "\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"document\"; filename=\"library."+type+
      "\"\r\nContent-Type: application/octet-stream\r\n\r\n";
    try{
      var body=HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString(prefix),
        HttpRequest.BodyPublishers.ofByteArray(content),HttpRequest.BodyPublishers.ofString("\r\n--"+boundary+"--\r\n"));
      var request=HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot"+token+"/sendDocument"))
        .timeout(Duration.ofSeconds(30)).header("Content-Type","multipart/form-data; boundary="+boundary).POST(body).build();
      return http.send(request,HttpResponse.BodyHandlers.discarding()).statusCode()==200;
    }catch(Exception unavailable){return false;}
  }

  boolean menu(long chat,String role) {
    if(username==null) return false;
    try {
      List<Map<String,String>> commands=new ArrayList<>();
      for(String line:(TelegramBot.HELP+(role.equals("ADMIN")?TelegramBot.STAFF+TelegramBot.STATUS:role.equals("MODERATOR")?TelegramBot.STATUS:"")).lines().toList()) {
        if(!line.startsWith("/") || !line.contains(" — ")) continue;
        String[] halves=line.split(" — ",2);
        commands.add(Map.of("command",halves[0].split(" ")[0].substring(1),"description",halves[1]));
      }
      call("setMyCommands",Map.of("scope",Map.of("type","chat","chat_id",chat),"commands",commands));
      return true;
    } catch(RuntimeException ignored) { return false; }
  }

  void acknowledge(String callback) {
    if (callback.isEmpty()) return;
    try {
      call("answerCallbackQuery", Map.of("callback_query_id",callback));
    } catch (RuntimeException ignored) {
      // The command has committed. Return its reply even if the tap has expired.
    }
  }

  private static final class Uneditable extends RuntimeException {}

  // Only a definite rejection permits a replacement. A timeout may mean the edit succeeded.
  boolean editMenu(Map<String,Object> reply) {
    var body=new HashMap<>(reply);
    body.remove("method");
    try {
      call("editMessageText",body);
      return true;
    } catch(Uneditable gone) {
      return false;
    } catch(RuntimeException ambiguous) {
      return true;
    }
  }

  byte[] download(String fileId)throws Exception{
    if(http==null||fileId==null||!fileId.matches("[A-Za-z0-9_-]{1,512}"))throw new IllegalArgumentException();
    var file=call("getFile",Map.of("file_id",fileId));
    String path=file.path("file_path").asString("");
    if(!path.matches("(?:photos|documents)/[A-Za-z0-9_-]+[.][A-Za-z0-9]{1,8}")||
        file.path("file_size").asLong(0)>AttachmentReader.LIMIT)throw new IllegalArgumentException();
    var req=HttpRequest.newBuilder(URI.create("https://api.telegram.org/file/bot"+token+"/"+path))
        .timeout(Duration.ofSeconds(10)).GET().build();
    var response=http.send(req,HttpResponse.BodyHandlers.ofInputStream());
    try(var in=response.body()){
      if(response.statusCode()!=200)throw new IllegalStateException();
      var read=new java.util.concurrent.FutureTask<byte[]>(()->in.readNBytes(AttachmentReader.LIMIT+1));
      Thread.startVirtualThread(read);
      byte[] data=read.get(10,java.util.concurrent.TimeUnit.SECONDS);
      if(data.length>AttachmentReader.LIMIT)throw new IllegalArgumentException();
      return data;
    }
  }
  private JsonNode call(String method, Object body) {
    var req = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot"+token+"/"+method))
        .timeout(Duration.ofSeconds(6)).header("Content-Type","application/json")
        .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body))).build();
    try {
      var response = http.send(req, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode()==400 && method.equals("editMessageText")){
        String error=mapper.readTree(response.body()).path("description").asString("").toLowerCase(Locale.ROOT);
        if(error.contains("message is not modified"))return mapper.readTree("true");
        if(error.contains("message to edit not found")||error.contains("message can't be edited"))throw new Uneditable();
      }
      if (response.statusCode()>=400 && response.statusCode()<500 && response.statusCode()!=408)throw new Refused(response.statusCode());
      if (response.statusCode()!=200) throw new IllegalStateException();
      var json = mapper.readTree(response.body());
      if (!json.path("ok").asBoolean(false)) throw new IllegalStateException();
      return json.path("result");
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException();
    } catch (java.io.IOException ex) {
      throw new IllegalStateException();
    }
  }
}
