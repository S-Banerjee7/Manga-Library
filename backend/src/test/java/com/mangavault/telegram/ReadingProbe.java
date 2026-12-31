package com.mangavault.telegram;

import com.mangavault.auth.Mail;
import com.mangavault.metadata.Releases;
import com.mangavault.moriarty.Governance;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import static com.mangavault.telegram.DeliveryPolicy.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Run inside the database fixture's rolled-back transaction. No outbound clients. */
public class ReadingProbe {
  public static void exercise(JdbcTemplate db,long owner,long entry){
    var json=new ObjectMapper();
    var policy=new DeliveryPolicy(db,json);
    var mail=mock(Mail.class);
    when(mail.ready()).thenReturn(true);
    when(mail.site()).thenReturn("https://example.org");
    when(mail.reading(anyString(),anyString(),anyString(),anyString())).thenReturn(Mail.Result.Uncertain,Mail.Result.Accepted);
    var tx=new TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(db.getDataSource()));
    var service=new ReadingDelivery(db,policy,mail,new TelegramGateway(json,"","https://example.org"),
        new Releases(db,null,null,null,null,json),tx);
    var email="reader:Email:"+owner;
    policy.write(email,0,new Rules(Set.of(Kind.Threshold),true,true,false,5,"Daily","20:00","00:00","00:00"),owner);
    var links=new ArrayList<Map<String,String>>();
    for(int i=4;i<=8;i++)links.add(Map.of("label",""+i,"readerUrl","https://example.org/chapter/"+i,"title","","date",""));
    db.update("update release_feeds set releases=?,listed_label='8' where feed_key='mu:coastal'",json.writeValueAsString(links));
    db.update("insert into lily_inbox(owner,entry_id,feed,label) values(?,?,'mu:coastal','8')",owner,entry);
    service.release(owner,db.queryForObject("select last_insert_id()",Long.class));
    var batch=service.claim(Channel.Email);
    assertEquals(1,batch.jobs().size());
    assertEquals(Kind.Threshold,batch.jobs().getFirst().event().kind());
    var result=service.submit(Channel.Email,batch);
    service.finish(batch,result);
    verify(mail).reading(eq("synthetic@example.org"),anyString(),argThat(s->s.contains("5 unread")&&s.contains("/chapter/4")&&s.contains("/chapter/8")),anyString());
    assertTrue(service.claim(Channel.Email).jobs().isEmpty());
    assertEquals("Uncertain",db.queryForObject("select state from reading_delivery where channel='Email' and owner=? and kind='Threshold'",String.class,owner));
    policy.write(email,1,new Rules(ALL,true,true,true,5,"Daily","20:00","00:00","00:00"),owner);
    for(var k:List.of(Kind.Season,Kind.Translation)){
      var event=new ReadingDelivery.Event(owner,entry,null,null,k,"8","fixture");
      service.enqueue(event,service.context(event));
      service.enqueue(event,service.context(event));
    }
    db.update("update reading_delivery set created=timestampadd(day,-2,utc_timestamp()),due=utc_timestamp() where owner=? and channel='Email' and state='Queued'",owner);
    batch=service.claim(Channel.Email);
    assertEquals(2,batch.jobs().size());
    service.finish(batch,service.submit(Channel.Email,batch));
    verify(mail).reading(eq("synthetic@example.org"),anyString(),argThat(s->s.contains("Season complete")&&s.contains("Translation resumed")),anyString());
    assertEquals(2,db.queryForObject("select sum(duplicates) from reading_delivery where owner=? and channel='Email'",Integer.class,owner));

    db.update("update moriarty_control set enabled=true,lily=true");
    db.update("insert into entries(owner,title,title_key,edition,status,rating,chapter) values(?,'Night Garden','night garden','manhwa','Completed',4.5,'56'),(?,'Sea Path','sea path','manhwa','Completed',4,'62'),(?,'Night Garden (Novel)','night garden novel','novel','Reading',null,''),(?,'Sea Path (Novel)','sea path novel','novel','Reading',null,'')",owner,owner,owner,owner);
    var shelf=new LilyShelf(db,new Governance(db));
    var key=new LilyDesk.Key(owner,1938,8);
    var state=new LilyDesk.ThreadState();
    for(String question:List.of("Show completed manhwa","Only those rated above four","Which have novels?","Add the unread novels to Originals."))
      assertNotNull(shelf.chain(key,state,question));
    assertEquals(1,state.selection.size());
    String code=shelf.pending.asMap().keySet().iterator().next();
    assertTrue(shelf.confirm(new LilyDesk.Key(owner,1939,8),code,true).get("text").toString().contains("expired"));
    assertTrue(shelf.confirm(key,code,true).get("text").toString().contains("Added 1"));
    assertTrue(shelf.confirm(key,code,true).get("text").toString().contains("expired"));
    assertEquals(1,db.queryForObject("select count(*) from entries where owner=? and shelves='Originals'",Integer.class,owner));
    assertEquals(1,db.queryForObject("select count(*) from moriarty_actions where owner=? and shelf='Originals'",Integer.class,owner));
  }
}
