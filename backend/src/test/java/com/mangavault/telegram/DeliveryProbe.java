package com.mangavault.telegram;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.mangavault.auth.Mail;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Run real delivery selection against the disposable server. Neither transport can reach the network. */
public class DeliveryProbe {
  public static void bulk(JdbcTemplate db,long reader){
    Mail mail=mock(Mail.class);
    when(mail.ready()).thenReturn(true);
    var owner=mock(com.mangavault.auth.Owner.class);
    when(owner.id()).thenReturn(reader);
    var gateway=new TelegramGateway(new tools.jackson.databind.ObjectMapper(),"","https://example.org");
    gateway.state="ready";
    var controller=new Topics(db,owner,mail,gateway);
    AlertRules.lock(db,reader);
    AlertRules.select(db,reader,17);
    long revision=db.queryForObject("select alert_revision from lily_preferences where owner=?",Long.class,reader);
    db.update("update telegram_links set paused=true where owner=?",reader);
    var all=new Topics.Change("chat",127,true,revision);
    assertThrows(IllegalArgumentException.class,()->controller.change(all));
    db.update("update telegram_links set paused=false where owner=?",reader);
    db.update("update accounts set general_lily=false,chat_topics=64 where id=?",reader);
    db.update("insert into notifications(owner,message,topic) values(?,'old activity',0),(?,'eligible reply',64)",reader,reader);
    controller.change(all);
    assertFalse(db.queryForObject("select chat_ok from notifications where owner=? and message='old activity'",Boolean.class,reader));
    assertTrue(db.queryForObject("select chat_ok from notifications where owner=? and message='eligible reply'",Boolean.class,reader));
    assertThrows(IllegalArgumentException.class,()->controller.change(all));
    controller.change(new Topics.Change("mail",127,true,revision+1));
    controller.change(new Topics.Change("chat",127,false,revision+2));
    assertEquals(17,db.queryForObject("select alerts from lily_preferences where owner=?",Integer.class,reader));
    assertEquals(1,db.queryForObject("select count(*) from entries where owner=? and alerts_excluded",Integer.class,reader));
    assertEquals(1,db.queryForObject("select count(*) from accounts where id=? and mail_topics=127 and email_general and email_chapters='tracked' and chat_topics=0 and not general_lily and not chat_chapters",Integer.class,reader));
    assertNotNull(controller.get());
  }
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
