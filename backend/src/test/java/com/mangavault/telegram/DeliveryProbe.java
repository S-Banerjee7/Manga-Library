package com.mangavault.telegram;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.mangavault.auth.Mail;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Run real delivery selection against the disposable server. Neither transport can reach the network. */
public class DeliveryProbe {
  public static void check(JdbcTemplate db,long reader,long chat,String expected,boolean enabled)throws Exception{
    Mail mail=mock(Mail.class);
    when(mail.site()).thenReturn("https://example.org");
    var messages=new ArrayList<String>();
    var gateway=new TelegramGateway(new tools.jackson.databind.ObjectMapper(),"","https://example.org"){
      @Override boolean send(Map<String,Object> msg){messages.add(msg.get("text").toString());return true;}
    };
    var news=new LilyNews(null,null,db,null,null,gateway,null,null,mail);
    var user=db.queryForMap("select *,email_general+0 general from accounts where id=?",reader);
    var link=db.queryForMap("""
      select l.*,a.chat_topics,0 general,1 ready_menu,0 reports,0 mask from telegram_links l
      join accounts a on a.id=l.owner where l.chat_id=? and l.owner=?
      """,chat,reader);
    news.digest(user);
    news.deliver(link);
    if(enabled){
      verify(mail).digest(anyString(),contains(expected));
      assertEquals(1,messages.size());
      assertTrue(messages.getFirst().contains(expected));
      assertTrue(messages.getFirst().contains("Garden"));
      assertFalse(messages.getFirst().contains("secret-login"));
    }else{
      verify(mail,never()).digest(anyString(),anyString());
      assertTrue(messages.isEmpty());
    }
  }
}
