package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.mangavault.metadata.MatchAssist.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest(properties={"vault.metadata=false","vault.password=integration-test-only"})
@Testcontainers(disabledWithoutDocker=true)
@org.springframework.test.annotation.DirtiesContext
class AssistDatabaseTest {
  @Container static MySQLContainer mysql = new MySQLContainer("mysql:8.4");
  @DynamicPropertySource static void db(DynamicPropertyRegistry r) {
    r.add("spring.datasource.url",mysql::getJdbcUrl);
    r.add("spring.datasource.username",mysql::getUsername);
    r.add("spring.datasource.password",mysql::getPassword);
  }
  @Autowired JdbcTemplate db;
  @Autowired MatchAssist assist;
  @Autowired ReviewJobs jobs;
  @MockitoBean MangaBaka provider;

  @Test @WithMockUser(username="admin")
  void previewApproveAndUndoWithConcurrentChanges() {
    long account=db.queryForObject("select id from accounts where username='admin'",Long.class);
    for (String name : List.of("Jade lantern","Glass garden","Later title"))
      db.update("""
          insert into entries(owner,title,title_key,chapter,sync_state,notes,favorite)
          values(?,?,?,'003.20',?,'keep',true)
          """,account,name,name.toLowerCase(Locale.ROOT),name.startsWith("Later")?"deferred":"review");
    when(provider.enabled()).thenReturn(true);
    when(provider.candidates("Glass garden")).thenReturn(MatchAssistTest.hits("Glass garden","manhwa",101));
    when(provider.candidates("Jade lantern")).thenReturn(MatchAssistTest.hits("Jade lantern","manga",102));
    var queue=assist.queue();
    assertEquals(2,queue.size());
    var job=jobs.start(new ReviewJobs.StartReview(null,0,true));
    var first=queue.getFirst();
    var step=new ReviewJobs.ReviewStep(job.run(),0,first.id(),first.revision());
    var original=jobs.step(step);
    assertEquals(1,jobs.job().checked());
    assertNotNull(original.token());
    var replay=jobs.step(step);
    assertNotNull(replay.token());
    assertNotEquals(original.token(),replay.token());
    verify(provider,times(1)).candidates("Glass garden");
    assertThrows(IllegalArgumentException.class,()->jobs.start(new ReviewJobs.StartReview(null,0,true)));
    jobs.discard(new ReviewJobs.CancelReview(job.run()));
    assertThrows(IllegalArgumentException.class,()->jobs.step(step));
    var tokens=queue.stream().map(i->assist.preview(new Check(i.id(),i.revision())).token()).toList();
    assertTrue(tokens.stream().allMatch(Objects::nonNull));
    assertEquals(0,count("catalogue"));
    assertThrows(IllegalArgumentException.class,()->assist.apply(new Batch(List.of(tokens.getFirst(),tokens.getFirst()))));
    var batch=new Batch(tokens);
    db.update("update entries set revision=revision+1 where title='Glass garden'");
    assertThrows(IllegalStateException.class,()->assist.apply(batch));
    assertEquals(0,count("catalogue"));
    assertEquals(0,count("prior_matches"));
    var fresh=new Batch(assist.queue().stream().map(i->assist.preview(new Check(i.id(),i.revision())).token()).toList());
    var receipt=assist.apply(fresh);
    assertTrue(assist.queue().isEmpty());
    assertEquals(2,count("entries where manga in (101,102) and sync_state='matched' and chapter='003.20' and favorite and notes='keep' and title in ('Jade lantern','Glass garden')"));
    assertThrows(IllegalStateException.class,()->assist.apply(fresh));
    assist.undo(receipt);
    assertEquals(2,assist.queue().size());
    assertEquals(0,count("prior_matches"));
    assertThrows(IllegalStateException.class,()->assist.undo(receipt));
    var again=assist.apply(new Batch(assist.queue().stream().map(i->assist.preview(new Check(i.id(),i.revision())).token()).toList()));
    db.update("update entries set revision=revision+1 where title='Glass garden'");
    assertThrows(IllegalStateException.class,()->assist.undo(again));
    assertEquals(2,count("entries where manga is not null"));
    db.update("insert into entries(owner,title,title_key,sync_state) values(?,'Glass garden','glass garden 2','review')",account);
    // A saved candidate cannot be applied over a second link to the same edition.
    when(provider.enabled()).thenReturn(false);
    var entry=assist.queue().getFirst();
    var offline=assist.preview(new Check(entry.id(),entry.revision()));
    assertFalse(offline.suggestions().isEmpty());
    assertNull(offline.suggestions().getFirst().choice());
    assertNull(offline.token());
  }

  int count(String from) {return db.queryForObject("select count(*) from "+from,Integer.class);}
}
