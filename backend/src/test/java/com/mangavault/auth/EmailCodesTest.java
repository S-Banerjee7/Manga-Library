package com.mangavault.auth;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest(properties={"vault.metadata=false","vault.password=synthetic-access-only","VAULT_MAX_ACCOUNTS=5"})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker=true)
@org.springframework.test.annotation.DirtiesContext
class EmailCodesTest {
  @Container static MySQLContainer mysql=new MySQLContainer("mysql:8.4");
  @DynamicPropertySource static void db(DynamicPropertyRegistry r){
    r.add("spring.datasource.url",mysql::getJdbcUrl);
    r.add("spring.datasource.username",mysql::getUsername);
    r.add("spring.datasource.password",mysql::getPassword);
  }
  @Autowired JdbcTemplate jdbc;

  @Autowired Access access;
  @Autowired EmailCodes codes;
  @Autowired Accounts accounts;
  @Autowired org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder;
  @org.springframework.test.context.bean.override.mockito.MockitoBean Mail mail;
  @Test void shortCodeLifecycle()throws Exception{
    String email="codefixture@gmail.com",secret="A1!"+UUID.randomUUID();
    var sent=new ArrayList<String>();
    org.mockito.Mockito.when(mail.ready()).thenReturn(true);
    org.mockito.Mockito.doAnswer(invocation->{sent.add(invocation.getArgument(2,String.class));return null;})
        .when(mail).send(org.mockito.Mockito.eq(email),org.mockito.Mockito.anyString(),org.mockito.Mockito.anyString());
    jdbc.update("update access_config set mode='public'");
    Runnable relax=()->jdbc.update("update code_limits set issued=timestampadd(minute,-2,utc_timestamp()) where bucket in (?,?)",
        EmailCodes.bucket("register",email),EmailCodes.bucket("reset",email));
    try{
      access.issue(email,"register",null);
      assertTrue(sent.getFirst().matches("[A-HJ-NP-Z2-9]{8}"));
      assertTrue(jdbc.queryForObject("select digest from access_tokens where mailbox=?",String.class,email).startsWith("$2"));
      assertTrue(jdbc.queryForObject("select timestampdiff(second,now(),expires) between 290 and 300 from access_tokens where mailbox=?",Boolean.class,email));
      assertThrows(IllegalArgumentException.class,()->access.issue(email,"register",null));
      var old=new Access.Form(email,"register",sent.getFirst(),"otpfixture",secret);
      relax.run();
      access.issue(email,"register",null);
      assertThrows(IllegalArgumentException.class,()->access.complete(old));
      var current=new Access.Form(email,"register",sent.getLast(),"otpfixture",secret);
      assertThrows(IllegalArgumentException.class,()->access.complete(new Access.Form(email,"reset",current.code(),null,secret)));
      access.complete(current);
      assertThrows(IllegalArgumentException.class,()->access.complete(current));
      codes.reserve("reset",email);
      access.deliver(email,"reset",null);
      var reset=new Access.Form(email,"reset",sent.getLast(),null,secret+"2");
      for(int i=0;i<5;i++)assertThrows(IllegalArgumentException.class,()->access.complete(new Access.Form(email,"reset","00000000",null,secret)));
      assertThrows(IllegalArgumentException.class,()->access.complete(reset));
      access.deliver(email,"reset",null);
      jdbc.update("update access_tokens set expires=now() where mailbox=?",email);
      assertThrows(IllegalArgumentException.class,()->access.complete(new Access.Form(email,"reset",sent.getLast(),null,secret)));
      access.deliver(email,"reset",null);
      var valid=new Access.Form(email,"reset",sent.getLast(),null,secret+"2");
      access.complete(valid);
      assertThrows(IllegalArgumentException.class,()->access.complete(valid));
      assertTrue(encoder.matches(secret+"2",accounts.findByVerifiedEmail(email).orElseThrow().passwordHash));
    }finally{
      jdbc.update("delete from accounts where username='otpfixture'");
      jdbc.update("update access_config set mode='closed'");
    }
  }
}
