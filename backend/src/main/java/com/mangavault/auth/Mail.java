package com.mangavault.auth;

import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import static com.mangavault.common.Brand.NAME;

public interface Mail {
  String site();
  void digest(String recipient,String body)throws Exception;
  boolean ready();
  void send(String recipient,String kind,String token) throws Exception;
}

@Component
@RequiredArgsConstructor
class Gmail implements Mail {
  final ObjectMapper json;
  final Environment env;
  final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
  String value(String k){return env.getProperty(k,"").strip();}
  public String site(){return value("PUBLIC_URL").isEmpty()?value("RENDER_EXTERNAL_URL"):value("PUBLIC_URL");}
  public boolean ready(){
    return "gmail".equals(value("MAIL_PROVIDER")) && value("MAIL_FROM").matches("[A-Za-z0-9._+-]+@gmail\\.com")
      && site().matches("https://[a-zA-Z0-9.-]+") && List.of("GMAIL_CLIENT_ID","GMAIL_CLIENT_SECRET","GMAIL_REFRESH_TOKEN")
        .stream().noneMatch(k->value(k).isBlank());
  }
  static final class ProviderError extends java.io.IOException {
    ProviderError(boolean refresh,int status){super((refresh?"OAuth":"Gmail API")+" HTTP "+status);}
  }
  String post(String url,String body,String access) throws Exception{
    var b=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12))
      .header("Content-Type",access==null?"application/x-www-form-urlencoded":"application/json");
    if(access!=null)b.header("Authorization","Bearer "+access);
    var res=http.send(b.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    if(res.statusCode()!=200)throw new ProviderError(access==null,res.statusCode());
    return res.body();
  }
  String bearer()throws Exception{
    if(!ready())throw new java.io.IOException();
    var form=new StringBuilder("grant_type=refresh_token");
    for(String field:List.of("client_id","client_secret","refresh_token"))
      form.append("&").append(field).append("=").append(URLEncoder.encode(value("GMAIL_"+field.toUpperCase(Locale.ROOT)),UTF_8));
    String bearer=json.readTree(post("https://oauth2.googleapis.com/token",form.toString(),null)).path("access_token").asString("");
    if(bearer.isEmpty())throw new java.io.IOException();
    return bearer;
  }
  @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
  void check(){
    var log=org.slf4j.LoggerFactory.getLogger(Gmail.class);
    if(!ready()){log.info("Lily mail disabled or incomplete");return;}
    Thread.startVirtualThread(()->{
      try{bearer();log.info("Lily Gmail OAuth refresh verified");}
      catch(Exception unavailable){log.warn("Lily Gmail OAuth refresh failed");}
    });
  }
  public void send(String recipient,String kind,String token)throws Exception{
    String purpose=switch(kind){
      case "invite" -> "Accept your private invitation";
      case "register" -> "Finish creating your account";
      case "bind" -> "Verify your Gmail address";
      case "reset" -> "Reset your password";
      default -> throw new IllegalArgumentException();
    };
    String route=kind.equals("bind")?"/settings":"/";
    String next=switch(kind){
      case "bind" -> "Open Account security in Settings and enter this code with your current password.";
      case "reset" -> "Choose Forgot your password, then enter this code and your new password. This signs out existing sessions and disconnects Lily chats.";
      case "invite" -> "Choose Use invitation. Choose your password, username and display name. Linking this mailbox is optional.";
      default -> "Return to Create account. Paste this code and choose your username and display name.";
    };
    deliver(recipient,purpose,"Hello, reader!\r\n\r\nLily here. I’ve saved your place at the library desk.\r\n\r\n"+
      purpose+"\r\n"+site()+route+"\r\n"+next+"\r\n\r\nYour private code (valid for 20 minutes)\r\n"+token+
      "\r\n\r\nOnly use this code on "+site()+". I’ll never ask you to share it by chat or email. If you weren’t expecting this, ignore this message. No changes have been made.\r\n\r\nLily the Librarian · "+NAME);
  }
  public void digest(String recipient,String body)throws Exception{
    deliver(recipient,"A note from Lily about your library","Hello, reader!\n\nI’ve gathered the latest news from your shelves. Here’s what changed since my last note.\n\n"+
      body+"\nYour progress stays where you left it. Choose your next read whenever you’re ready.\n\nLily the Librarian · "+NAME+
      "\nManage or stop these emails in Settings\n"+site()+"/settings#delivery");
  }
  void deliver(String recipient,String subject,String body)throws Exception{
    if(!Access.address(recipient).equals(recipient))throw new IllegalArgumentException();
    String bearer=bearer();
    String message="From: "+com.mangavault.common.Brand.MAIL_SENDER+" <"+value("MAIL_FROM")+">\r\nTo: "+recipient+
      "\r\nSubject: "+NAME+" - "+subject+"\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n"+
      Base64.getMimeEncoder().encodeToString(body.getBytes(UTF_8));
    post("https://gmail.googleapis.com/gmail/v1/users/me/messages/send",
      json.writeValueAsString(Map.of("raw",Base64.getUrlEncoder().withoutPadding().encodeToString(message.getBytes(UTF_8)))),bearer);
  }
}
