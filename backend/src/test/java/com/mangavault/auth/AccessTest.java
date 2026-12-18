package com.mangavault.auth;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest(properties={"vault.metadata=false","vault.password=synthetic-access-only","VAULT_MAX_ACCOUNTS=5"})
@Testcontainers(disabledWithoutDocker=true)
@org.springframework.test.annotation.DirtiesContext
class AccessTest {
  @Container static MySQLContainer mysql=new MySQLContainer("mysql:8.4");
  @DynamicPropertySource static void db(DynamicPropertyRegistry r){
    r.add("spring.datasource.url",mysql::getJdbcUrl);
    r.add("spring.datasource.username",mysql::getUsername);
    r.add("spring.datasource.password",mysql::getPassword);
  }
  @Autowired JdbcTemplate jdbc;
  @Autowired Access access;
  @Autowired Profiles profiles;
  @Autowired Accounts accounts;
  @Autowired org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder;
  @Test void redemptionAndAdmissionRace()throws Exception{
    String email="reader@example.invalid";
    String secret=UUID.randomUUID().toString();
    String token=secret.replace("-","");
    var form=new Access.Form(null,"invite",token,"example",secret);
    assertEquals("closed",access.mode());
    jdbc.update("insert into access_tokens values(?,'invite',null,?,timestampadd(minute,10,now()))",Access.hash(token),email);
    assertThrows(IllegalArgumentException.class,()->access.complete(form));
    jdbc.update("update access_config set mode='invite'");
    access.complete(form);
    assertThrows(IllegalArgumentException.class,()->access.complete(form));
    var user=accounts.findByVerifiedEmail(email).orElseThrow();
    assertEquals("READER",user.role);
    assertTrue(encoder.matches(secret,user.passwordHash));
    String reset=UUID.randomUUID().toString().replace("-","");
    jdbc.update("insert into access_tokens values(?,'reset',?,?,timestampadd(minute,10,now()))",Access.hash(reset),user.id,email);
    access.complete(new Access.Form(null,"reset",reset,null,secret+"2"));
    var changed=accounts.findByVerifiedEmail(email).orElseThrow();
    assertEquals(user.sessionVersion+1,changed.sessionVersion);
    assertTrue(encoder.matches(secret+"2",changed.passwordHash));
    var gate=new CountDownLatch(1);
    try(var pool=Executors.newFixedThreadPool(5)){
      List<Future<Boolean>> futures=new ArrayList<>();
      for(int i=0;i<5;i++){
        String name="racer"+i;
        futures.add(pool.submit(()->{
          gate.await();
          try{profiles.create(new Profiles.Create(name,secret));return true;}
          catch(IllegalArgumentException e){assertTrue(e.getMessage().contains("limit"));return false;}
        }));
      }
      gate.countDown();
      int admitted=0;
      for(var result:futures)if(result.get(60,TimeUnit.SECONDS))admitted++;
      assertEquals(3,admitted);
      assertEquals(5,accounts.count());
    }
  }
}
