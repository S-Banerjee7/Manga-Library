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

interface Mail {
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
  String site(){return value("PUBLIC_URL").isEmpty()?value("RENDER_EXTERNAL_URL"):value("PUBLIC_URL");}
  public boolean ready(){
    return "gmail".equals(value("MAIL_PROVIDER")) && value("MAIL_FROM").matches("[A-Za-z0-9._+-]+@gmail\\.com")
      && site().matches("https://[a-zA-Z0-9.-]+") && List.of("GMAIL_CLIENT_ID","GMAIL_CLIENT_SECRET","GMAIL_REFRESH_TOKEN")
        .stream().noneMatch(k->value(k).isBlank());
  }
  String post(String url,String body,String access) throws Exception{
    var b=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12))
      .header("Content-Type",access==null?"application/x-www-form-urlencoded":"application/json");
    if(access!=null)b.header("Authorization","Bearer "+access);
    var res=http.send(b.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    if(res.statusCode()!=200)throw new java.io.IOException("Email unavailable");
    return res.body();
  }
  public void send(String recipient,String kind,String token)throws Exception{
    if(!ready())throw new java.io.IOException();
    var form=new StringBuilder("grant_type=refresh_token");
    for(String field:List.of("client_id","client_secret","refresh_token"))
      form.append("&").append(field).append("=").append(URLEncoder.encode(value("GMAIL_"+field.toUpperCase(Locale.ROOT)),UTF_8));
    String bearer=json.readTree(post("https://oauth2.googleapis.com/token",form.toString(),null)).path("access_token").asString("");
    if(bearer.isEmpty())throw new java.io.IOException();
    String message="From: "+NAME+" <"+value("MAIL_FROM")+">\r\nTo: "+recipient+
      "\r\nSubject: "+NAME+" - "+kind+"\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n"+
      "Your "+kind+" code for "+site()+" is:\r\n\r\n"+token+
      "\r\n\r\nEnter it only on that site within 20 minutes. Never share this code. Ignore this email if you did not request it.";
    post("https://gmail.googleapis.com/gmail/v1/users/me/messages/send",
      json.writeValueAsString(Map.of("raw",Base64.getUrlEncoder().withoutPadding().encodeToString(message.getBytes(UTF_8)))),bearer);
  }
}
