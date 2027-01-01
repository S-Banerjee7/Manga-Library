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
  enum Result { Accepted, Retry, Rejected, Uncertain }
  default Result reading(String recipient,String subject,String plain,String html){return Result.Rejected;}
  default String sender(){return "";}
  String site();
  void digest(String recipient,String body)throws Exception;
  boolean ready();
  void checkConnection() throws Exception;
  void send(String recipient,String kind,String token) throws Exception;
}

@Component
@RequiredArgsConstructor
class Gmail implements Mail {
  final ObjectMapper json;
  final Environment env;
  final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
  String value(String k){return env.getProperty(k,"").strip();}
  public String sender(){return ready()?value("MAIL_FROM").substring(0,1)+"•••@gmail.com":"";}
  public String site(){return value("PUBLIC_URL").isEmpty()?value("RENDER_EXTERNAL_URL"):value("PUBLIC_URL");}
  public boolean ready(){
    return "gmail".equals(value("MAIL_PROVIDER")) && value("MAIL_FROM").matches("[A-Za-z0-9._+-]+@gmail\\.com")
      && site().matches("https://[a-zA-Z0-9.-]+") && List.of("GMAIL_CLIENT_ID","GMAIL_CLIENT_SECRET","GMAIL_REFRESH_TOKEN")
        .stream().noneMatch(k->value(k).isBlank());
  }
  static final class ProviderError extends java.io.IOException {
    final int status;
    ProviderError(boolean refresh,int status){super((refresh?"OAuth":"Gmail API")+" HTTP "+status);this.status=status;}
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
  public void checkConnection() throws Exception { bearer(); }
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
    if(kind.equals("diagnostic")){
      deliver(recipient,"Gmail delivery test","You requested this check from the administrator panel. If you can read this, your mailbox received the test. No account settings changed.\n\nLily · Library desk","",site()+"/admin?tab=gmail");
      return;
    }
    if(kind.equals("existing")){
      deliver(recipient,"You already have an account","This Gmail address is already connected. Sign in with your username or choose Forgot your password. If you didn’t request an account, you can ignore this email.","",site()+"/");
      return;
    }
    String purpose=switch(kind){
      case "invite" -> "Accept your private invitation";
      case "register" -> "Finish creating your account";
      case "bind" -> "Verify your Gmail address";
      case "reset" -> "Reset your password";
      default -> throw new IllegalArgumentException();
    };
    String route=kind.equals("bind")?"/settings":"/";
    String next=switch(kind){
      case "bind" -> "Open Gmail in Settings and enter this code with your current password.";
      case "reset" -> "Choose Forgot your password, then enter this code and your new password. This signs out existing sessions and disconnects Lily chats.";
      case "invite" -> "Choose Use invitation. Choose your password, username and display name. Linking this mailbox is optional.";
      default -> "Return to Create account. Paste this code and choose your username and display name.";
    };
    String ttl=EmailCodes.shortCode(kind)?(EmailCodes.lifetime(env)%60==0?EmailCodes.lifetime(env)/60+" min":EmailCodes.lifetime(env)+" seconds"):"20 minutes";
    deliver(recipient,purpose,next+"\n\nYour code expires in "+ttl+". Use it only on "+site()+". Never share it with anyone. If you didn’t request this, ignore this email.",token,site()+route);
  }
  public void digest(String recipient,String body)throws Exception{
    if(body.startsWith("Your reading year · ")){
      deliver(recipient,"Your year in chapters",body+"\nManage recaps in Settings.","",site()+"/settings#delivery");
      return;
    }
    boolean releases=body.contains("NEW ON YOUR SHELVES");
    String subject=releases?(body.startsWith("FROM THE LIBRARY DESK")?"New chapters and account updates":"New chapters in your library"):"Replies and account updates";
    if(body.contains("catalogue reports a publication change"))subject=releases?"New chapters and series updates":"Series status update";
    deliver(recipient,digestSubject(body,subject),body,"",site()+"/settings#delivery");
  }
  static String digestSubject(String body,String fallback){
    var items=body.lines().filter(s->s.startsWith("• ")).toList();
    if(items.size()==1 && items.getFirst().startsWith("• Dropbox backup · "))
      return items.getFirst().endsWith(" · uploaded and verified. See Database & Backup.")
          ?"Dropbox backup verified":"Check your Dropbox backup";
    return fallback;
  }
  static String plainDigest(String body){
    return body.strip().replace("FROM THE LIBRARY DESK","Account activity")
        .replace("NEW ON YOUR SHELVES","New chapters").replace("\n• ","\n\n• ")
        +"\n\nManage email updates in Settings.";
  }
  static String digestHtml(String site,String subject,String body){
    var out=new StringBuilder("""
        <!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"></head>
        <body style="margin:0;background:#f4f3fa;font-family:Arial,sans-serif;color:#282339">
        <div style="max-width:540px;margin:auto;padding:20px 16px;background:#fff;overflow-wrap:anywhere">
        <strong style="font-size:15px;color:#6038ad">%s</strong>
        <h1 style="margin:16px 0 14px;font-size:21px;line-height:1.25">%s</h1>
        """.formatted(NAME,escape(subject)));
    boolean single=body.lines().filter(s->s.startsWith("• ")).count()==1;
    for(String line:body.lines().toList()){
      if(line.isBlank())continue;
      if(line.equals("FROM THE LIBRARY DESK")||line.equals("NEW ON YOUR SHELVES")){
        if(!single)out.append("<h2 style='font-size:16px;margin:24px 0 4px;color:#604594'>")
            .append(line.startsWith("FROM")?"Account activity":"New chapters").append("</h2>");
      }else if(line.startsWith("• ")){
        String item=line.substring(2);
        out.append("<div style='border-top:1px solid #e0dceb;padding:15px 0 5px;margin-top:12px;font-size:16px;line-height:1.5'>");
        if(item.startsWith("Dropbox backup · ")){
          String[] parts=item.split(" · ",3);
          if(parts.length==3){
            String result=parts[2].replace(". See Database & Backup.","");
            out.append("<strong>").append(result.equals("uploaded and verified")?"The backup was uploaded and verified.":"Dropbox backup · "+escape(result))
              .append("</strong><div style='font-size:14px;margin-top:8px'>").append(escape(parts[1]))
              .append(" backup</div><div style='font-size:14px;margin-top:8px'>View details in Database &amp; Backup.</div>");
          }else out.append(escape(item));
        }else out.append(escape(item));
        out.append("</div>");
      }else if(line.startsWith(site+"/")){
        out.append("<a style='display:inline-block;padding:6px 0;color:#5d36ad' href='").append(escape(line))
          .append("'>").append(line.contains("#discussion")?"View conversation":"View in library").append(" →</a>");
      }else out.append("<div style='font-size:14px;line-height:1.5'>").append(escape(line)).append("</div>");
    }
    return out.append("<div style='border-top:1px solid #e0dceb;margin-top:24px;padding:16px 0 4px;font-size:14px'>")
        .append("<a style='display:inline-block;padding:8px 0;color:#5d36ad' href='").append(escape(site))
        .append("/settings#delivery'>Email settings →</a></div></div></body></html>").toString();
  }
  static String escape(String text){
    return org.springframework.web.util.HtmlUtils.htmlEscape(text,"UTF-8");
  }
  static String part(String boundary,String type,String content){
    return "--"+boundary+"\r\nContent-Type: text/"+type+"; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n"+
        Base64.getMimeEncoder().encodeToString(content.getBytes(UTF_8))+"\r\n";
  }
  void deliver(String recipient,String subject,String body,String code,String url)throws Exception{
    if(!Access.address(recipient).equals(recipient))throw new IllegalArgumentException();
    String bearer=bearer();
    String boundary="glyph-"+UUID.randomUUID();
    String action=url.endsWith("#delivery")?"Manage email updates":"Open "+NAME;
    var lines=new StringBuilder();
    for(String line:body.lines().toList()){
      if(subject.equals("Your year in chapters")&&line.matches("[A-Z][a-z]{2} · [0-9.]+ chapters"))
        lines.append("<span style='display:inline-block;background:#f1edff;color:#52359c;border-radius:8px;padding:6px;margin:3px;width:135px;font-size:13px'>").append(escape(line)).append("</span>");
      else if(subject.equals("Your year in chapters")&&(line.startsWith("Your reading")||line.equals("Most progress")))
        lines.append("<strong style='display:block;color:#6236ac;padding:12px 0 6px'>").append(escape(line)).append("</strong>");
      else if(line.startsWith(site()+"/"))
        lines.append("<a style='color:#6540ad' href='").append(escape(line)).append("'>View in library →</a><br>");
      else lines.append(escape(line)).append("<br>");
    }
    String html="""
        <!doctype html><html><body style="margin:0;background:#f2f0fa;padding:20px 10px;font:16px/1.6 Arial,sans-serif;color:#272039">
        <div style="max-width:540px;margin:auto;border-radius:16px;background:white;overflow:hidden">
        <div style="background:#352073;background-image:linear-gradient(115deg,#231343,#6835bf,#12676b);padding:20px 26px;color:#dac6ff;font-size:21px"><strong>%s</strong></div>
        <div style="padding:22px"><h1 style="font-size:22px;margin:0 0 18px">%s</h1>%s<p>%s</p>
        <a style="display:inline-block;background:#653dc0;border-radius:9px;padding:11px 20px;color:white;text-decoration:none" href="%s">%s</a>
        </div></div></body></html>
        """.formatted(NAME,escape(subject),code.length()==8?"<div style='border-radius:14px;background:#f1edff;border:1px solid #d6c8ff;text-align:center;padding:18px 2px'><div style='font:700 11px Arial;color:#6445b2;letter-spacing:2px;margin-bottom:8px'>ONE-TIME CODE</div><strong style='font:700 24px monospace;letter-spacing:4px;color:#43248e'>"+escape(code)+"</strong></div>":code.isEmpty()?"":"<div style='padding:16px;background:#f2edff;color:#50229b;word-break:break-all;font: bold 17px monospace'>"+escape(code)+"</div>",lines,escape(url),action);
    if(url.endsWith("#delivery")&&!subject.equals("Your year in chapters")){
      html=digestHtml(site(),subject,body);
      body=plainDigest(body);
    }
    String message="From: "+NAME+" <"+value("MAIL_FROM")+">\r\nTo: "+recipient+
      "\r\nSubject: "+NAME+" - "+subject+"\r\nMIME-Version: 1.0\r\nContent-Type: multipart/alternative; boundary=\""+boundary+"\"\r\n\r\n"+
      part(boundary,"plain",subject+"\n\n"+code+"\n\n"+body+"\n"+url)+part(boundary,"html",html)+"--"+boundary+"--\r\n";
    submit(message,bearer);
  }
  public Result reading(String recipient,String subject,String plain,String html){
    String access;
    if(!ready())return Result.Retry;
    try{
      if(!Access.address(recipient).equals(recipient))return Result.Rejected;
      access=bearer();
    }catch(ProviderError ex){return ex.status==429||ex.status>=500?Result.Retry:Result.Rejected;}
    catch(Exception unavailable){return Result.Retry;}
    String boundary="glyph-"+UUID.randomUUID();
    String encoded="=?UTF-8?B?"+Base64.getEncoder().encodeToString(subject.getBytes(UTF_8))+"?=";
    String message="From: "+NAME+" <"+value("MAIL_FROM")+">\r\nTo: "+recipient+
      "\r\nSubject: "+encoded+"\r\nMIME-Version: 1.0\r\nContent-Type: multipart/alternative; boundary=\""+boundary+"\"\r\n\r\n"+
      part(boundary,"plain",plain)+part(boundary,"html",html)+"--"+boundary+"--\r\n";
    try{submit(message,access);return Result.Accepted;}
    catch(ProviderError ex){
      if(ex.status==429||ex.status==401)return Result.Retry;
      return ex.status>=500||ex.status==408?Result.Uncertain:Result.Rejected;
    }catch(Exception unknown){return Result.Uncertain;}
  }
  void submit(String message,String bearer)throws Exception{
    post("https://gmail.googleapis.com/gmail/v1/users/me/messages/send",
      json.writeValueAsString(Map.of("raw",Base64.getUrlEncoder().withoutPadding().encodeToString(message.getBytes(UTF_8)))),bearer);
  }
}
