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
class AccessTest {
  @Container static MySQLContainer mysql=new MySQLContainer("mysql:8.4");
  @DynamicPropertySource static void db(DynamicPropertyRegistry r){
    r.add("spring.datasource.url",mysql::getJdbcUrl);
    r.add("spring.datasource.username",mysql::getUsername);
    r.add("spring.datasource.password",mysql::getPassword);
  }
  @Autowired JdbcTemplate jdbc;
  @Test void capacityConfiguration() throws Exception {
    var independent=new Profiles(null,jdbc,null);
    assertEquals(5,independent.capacity().limit());
    for(String invalid:List.of("", "0","-1","2.5","lots","2147483648"))
      assertThrows(IllegalArgumentException.class,()->independent.configureCapacity(invalid));
    long used=independent.capacity().used();
    independent.configureCapacity("1");
    assertTrue(independent.full());
    assertEquals(used,independent.capacity().used());
    assertEquals(0,independent.capacity().remaining());
    independent.configureCapacity("12");
    assertEquals(12-used,independent.capacity().remaining());
  }

  @org.springframework.test.context.bean.override.mockito.MockitoBean Mail mail;
  @Autowired com.mangavault.telegram.LilyNews news;
  @Autowired com.mangavault.telegram.TelegramBot bot;
  @org.springframework.test.context.bean.override.mockito.MockitoBean com.mangavault.recovery.RecoveryService recovery;
  @Test void lilyBackupNeedsFreshAdminConfirmation(){
    long id=accounts.findByUsername("admin").orElseThrow().id;
    org.mockito.Mockito.when(recovery.configured()).thenReturn(true);
    org.mockito.Mockito.when(recovery.report(org.mockito.Mockito.anyString())).thenReturn("test report");
    long chat=44332;
    bot.handle(2,1,chat,"/start "+bot.issue(id));
    assertTrue(bot.handle(2,106,chat,"/weekly").toString().contains("This week"));
    assertTrue(bot.handle(2,101,chat,"/trending").toString().contains("/trending novel"));
    assertTrue(bot.handle(2,102,chat,"/foryou").toString().contains("For You"));
    assertTrue(bot.handle(2,103,chat,"/trending manga").toString().contains("Trending"));
    assertTrue(bot.handle(2,105,chat,"/trending manga local").toString().contains("Switch to Global"));
    assertFalse(bot.handle(2,104,chat+1,"/trending").toString().contains("Trending"));
    long seq=2;
    for(var command:List.of("/backups","/backupstatus","/dbstatus")){
      assertEquals("test report",bot.handle(2,seq++,chat,command).get("text"));
      org.mockito.Mockito.verify(recovery).report(command);
    }
    assertTrue(bot.handle(2,seq++,chat,"/backup").toString().contains("Create backup"));
    String first=jdbc.queryForObject("select backup_nonce from telegram_links where chat_id=?",String.class,chat);
    bot.handle(2,seq++,chat,"/cancel");
    assertTrue(bot.handle(2,seq++,chat,"/runbackup "+first).toString().contains("expired"));
    org.mockito.Mockito.verify(recovery,org.mockito.Mockito.never()).start(org.mockito.Mockito.anyLong(),org.mockito.Mockito.anyString(),org.mockito.Mockito.any());
    bot.handle(2,seq++,chat,"/backup");
    String next=jdbc.queryForObject("select backup_nonce from telegram_links where chat_id=?",String.class,chat);
    assertTrue(bot.handle(2,seq++,chat,"/runbackup "+next).toString().contains("Backup requested"));
    assertTrue(bot.handle(2,seq++,chat,"/runbackup "+next).toString().contains("expired"));
    org.mockito.Mockito.verify(recovery,org.mockito.Mockito.timeout(5000).times(1)).start(org.mockito.Mockito.eq(id),org.mockito.Mockito.eq("Telegram"),org.mockito.Mockito.any());
  }
  @Autowired Access access;
  @Autowired Profiles profiles;
  @Autowired Accounts accounts;
  @Autowired com.mangavault.library.Library library;
  @Autowired org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder;
  @Autowired org.springframework.test.web.servlet.MockMvc mvc;
  @Test
  void bindWithBrowserJson()throws Exception{
    org.mockito.Mockito.when(mail.ready()).thenReturn(true);
    var login=mvc.perform(post("/api/login").with(csrf()).param("username","admin")
        .param("password","synthetic-access-only")).andExpect(status().isNoContent()).andReturn();
    var session=(org.springframework.mock.web.MockHttpSession)login.getRequest().getSession(false);
    assertNotNull(session);
    String url="/api/account/email";
    // Send the exact two fields from Settings, without the invite-only skipBinding flag.
    String request="""
        {"email":"test.inbox+alias@gmail.com","password":"synthetic-access-only"}
        """;
    mvc.perform(post(url).session(session).servletPath(url).with(csrf()).contentType("application/json").content(request))
        .andExpect(status().isOk());
    var capture=org.mockito.ArgumentCaptor.forClass(String.class);
    org.mockito.Mockito.verify(mail).send(org.mockito.Mockito.eq("testinbox@gmail.com"),
        org.mockito.Mockito.eq("bind"),capture.capture());
    assertTrue(accounts.findByVerifiedEmail("testinbox@gmail.com").isEmpty());
    String confirmation="""
        {"email":"test.inbox+alias@gmail.com","password":"synthetic-access-only","code":"%s"}
        """.formatted(capture.getValue());
    mvc.perform(post(url).session(session).servletPath(url).with(csrf()).contentType("application/json").content(confirmation))
        .andExpect(status().isOk());
    assertEquals("admin",accounts.findByVerifiedEmail("testinbox@gmail.com").orElseThrow().username);
    String test="/api/admin/gmail/test",check="/api/admin/gmail/check";
    mvc.perform(post(test).session(session).servletPath(test)).andExpect(status().isForbidden());
    for(String role:List.of("READER","MODERATOR")){
      var person=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("guest").roles(role);
      mvc.perform(post(test).servletPath(test).with(person).with(csrf())).andExpect(status().isForbidden());
    }
    mvc.perform(post(check).session(session).servletPath(check).with(csrf())).andExpect(status().isOk());
    org.mockito.Mockito.verify(mail).checkConnection();
    mvc.perform(post(test).session(session).servletPath(test).with(csrf()).param("email","other@gmail.com")).andExpect(status().isOk());
    org.mockito.Mockito.verify(mail).send("testinbox@gmail.com","diagnostic","");
    mvc.perform(post(test).session(session).servletPath(test).with(csrf())).andExpect(status().isBadRequest());
    mvc.perform(post(url).session(session).servletPath(url).with(csrf()).contentType("application/json").content(confirmation))
        .andExpect(status().isBadRequest());
    String unlink=url+"/unlink";
    mvc.perform(post(unlink).session(session).servletPath(unlink).with(csrf()).contentType("application/json").content(request))
        .andExpect(status().isOk());
    assertTrue(accounts.findByVerifiedEmail("testinbox@gmail.com").isEmpty());
  }
  @Test void chartPermissionsAndPersonalColours()throws Exception{
    String url="/api/discover/chart-sources";
    String body="""
        {"sources":["mb"],"previous":["mu","mb"]}
        """;
    var reader=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("reader").roles("READER");
    var moderator=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("mod").roles("MODERATOR");
    mvc.perform(post(url).servletPath(url).with(reader).with(csrf()).contentType("application/json").content(body))
        .andExpect(status().isForbidden());
    try{
      mvc.perform(post(url).servletPath(url).with(moderator).with(csrf()).contentType("application/json").content(body))
          .andExpect(status().isOk());
      assertEquals("mb",jdbc.queryForObject("select sources from chart_settings",String.class));
      mvc.perform(post(url).servletPath(url).with(moderator).with(csrf()).contentType("application/json").content(body))
          .andExpect(status().isBadRequest());
    }finally{jdbc.update("update chart_settings set sources='mu,mb'");}
    jdbc.update("insert into accounts(username,password_hash,role) values('coloursample','fixture','READER')");
    try{
      String path="/api/account/appearance";
      var sample=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("coloursample").roles("READER");
      String colour="""
          {"accent":"mint"}
          """;
      mvc.perform(post(path).servletPath(path).with(sample).with(csrf()).contentType("application/json").content(colour))
          .andExpect(status().isOk());
      assertEquals("mint",jdbc.queryForObject("select accent from accounts where username='coloursample'",String.class));
      assertEquals("violet",jdbc.queryForObject("select accent from accounts where username='admin'",String.class));
      mvc.perform(post(path).servletPath(path).with(sample).with(csrf()).contentType("application/json").content(colour.replace("mint","unknown")))
          .andExpect(status().isBadRequest());
    }finally{jdbc.update("delete from accounts where username='coloursample'");}
  }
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
      access.deliver(email,"reset",null);
      var reset=new Access.Form(email,"reset",sent.getLast(),null,secret+"2");
      // The public reset path reserves this bucket before scheduling the delivery.
      jdbc.update("insert ignore into code_limits(bucket,started,issued,requests) values(?,now(),now(),1)",EmailCodes.bucket("reset",email));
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
  @Test void registrationChecksDeliveryBeforeReturning()throws Exception{
    org.mockito.Mockito.when(mail.ready()).thenReturn(true);
    org.mockito.Mockito.doThrow(new java.io.IOException()).when(mail).send(
        org.mockito.Mockito.eq("failedregistration@gmail.com"),org.mockito.Mockito.eq("register"),org.mockito.Mockito.anyString());
    assertThrows(IllegalArgumentException.class,()->access.issue("failedregistration@gmail.com","register",null));
    assertEquals(0,jdbc.queryForObject("select count(*) from access_tokens where mailbox='failedregistration@gmail.com'",Integer.class));
    assertThrows(IllegalArgumentException.class,()->Profiles.check("abcdefgh"));
    Profiles.check("Garden1!");
  }
  @Test void trustedDeviceResumesAndLogoutRevokes()throws Exception{
    var login=mvc.perform(post("/api/login").with(csrf()).param("username","admin").param("remember","yes")
        .param("password","synthetic-access-only")).andExpect(status().isNoContent()).andReturn();
    var cookie=login.getResponse().getCookies();
    var device=Arrays.stream(cookie).filter(c->c.getName().equals("glyph_device")&&c.getMaxAge()>0).findFirst().orElseThrow();
    assertTrue(device.isHttpOnly());
    var restored=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/session")
        .servletPath("/api/session").cookie(device)).andReturn();
    assertTrue(restored.getResponse().getContentAsString().contains("\"authenticated\":true"));
    mvc.perform(post("/api/logout").cookie(device).with(csrf())).andExpect(status().isNoContent());
    assertEquals(0,jdbc.queryForObject("select count(*) from trusted_device",Integer.class));
  }
  @Test void verifyBindingAndDeliveryErrors()throws Exception{
    org.mockito.Mockito.when(mail.ready()).thenReturn(true);
    long id=accounts.findByUsername("admin").orElseThrow().id;
    String email="binding@gmail.com";
    access.issue(email,"bind",id);
    var token=org.mockito.ArgumentCaptor.forClass(String.class);
    org.mockito.Mockito.verify(mail).send(org.mockito.Mockito.eq(email),org.mockito.Mockito.eq("bind"),token.capture());
    assertThrows(IllegalArgumentException.class,()->access.issue(email,"bind",id));
    var form=new Access.Form(email,"bind",token.getValue(),null,"synthetic-access-only");
    access.confirm(id,form);
    assertTrue(accounts.findByVerifiedEmail(email).isPresent());
    assertThrows(IllegalArgumentException.class,()->access.confirm(id,form));
    jdbc.update("update accounts set verified_email=null where id=?",id);
    org.mockito.Mockito.doThrow(new java.io.IOException()).when(mail).send(
        org.mockito.Mockito.eq("failure@gmail.com"),org.mockito.Mockito.eq("bind"),org.mockito.Mockito.anyString());
    assertThrows(IllegalArgumentException.class,()->access.issue("failure@gmail.com","bind",id));
    assertEquals(0,jdbc.queryForObject("select count(*) from access_tokens where mailbox='failure@gmail.com'",Integer.class));
  }
  @Test void redemptionAndAdmissionRace()throws Exception{
    String email="reader@gmail.com";
    assertEquals(email,Access.address("R.e.Ader+news@googlemail.com"));
    assertThrows(IllegalArgumentException.class,()->Access.address("x@example.invalid"));
    String secret="A1!"+UUID.randomUUID().toString();
    String token=secret.substring(3).replace("-","");
    var form=new Access.Form(null,"invite",token,"example",secret);
    assertEquals("closed",access.mode());
    for(String kind:List.of("invite","register")){
      String mode=kind.equals("invite")?"invite":"public";
      jdbc.update("update access_config set mode=?",mode);
      String code=UUID.randomUUID().toString().replace("-","");
      jdbc.update("insert into access_tokens values(?,?,null,?,timestampadd(minute,10,now()))",Access.hash(code),kind,email);
      access.complete(new Access.Form(null,kind,code,"tester",secret,"Test Reader",true));
      assertEquals("Test Reader",jdbc.queryForObject("select display_name from accounts where username='tester'",String.class));
      assertEquals(kind.equals("register"),accounts.findByVerifiedEmail(email).isPresent());
      assertEquals(mode,jdbc.queryForObject("select joined_via from accounts where username='tester'",String.class));
      jdbc.update("update access_config set mode='closed'");
      mvc.perform(post("/api/login").with(csrf()).param("username","tester").param("password",secret))
          .andExpect(status().isNoContent());
      if(kind.equals("register")){
        mvc.perform(post("/api/login").with(csrf()).param("username","Read.er+test@googlemail.com").param("password",secret))
            .andExpect(status().isNoContent());
      }else{
        mvc.perform(post("/api/login").with(csrf()).param("username",email).param("password",secret))
            .andExpect(status().isUnauthorized());
      }
      jdbc.update("delete from accounts where username='tester'");
    }
    jdbc.update("update access_config set mode='closed'");
    jdbc.update("insert into access_tokens values(?,'invite',null,?,timestampadd(minute,10,now()))",Access.hash(token),email);
    assertThrows(IllegalArgumentException.class,()->access.complete(form));
    jdbc.update("update access_config set mode='invite'");
    access.complete(form);
    assertThrows(IllegalArgumentException.class,()->access.complete(form));
    var user=accounts.findByVerifiedEmail(email).orElseThrow();
    assertEquals("READER",user.role);
    assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->
      jdbc.update("update accounts set verified_email=? where role='ADMIN'",Access.address("read.er+second@gmail.com")));
    assertTrue(encoder.matches(secret,user.passwordHash));
    String reset=UUID.randomUUID().toString().replace("-","");
    jdbc.update("insert into access_tokens values(?,'reset',?,?,timestampadd(minute,10,now()))",Access.hash(reset),user.id,email);
    access.complete(new Access.Form(null,"reset",reset,null,secret+"2"));
    var changed=accounts.findByVerifiedEmail(email).orElseThrow();
    assertEquals(user.sessionVersion+1,changed.sessionVersion);
    assertTrue(encoder.matches(secret+"2",changed.passwordHash));
    org.mockito.Mockito.when(mail.site()).thenReturn("https://example.invalid");
    jdbc.update("update accounts set email_general=true,email_chapters='favorites' where id=?",user.id);
    jdbc.update("insert into notifications(owner,message) values(?,'Reader replied')",user.id);
    jdbc.update("insert into entries(owner,title,title_key,chapter,favorite,feed_override,sync_state) values(?,'Frost','frost','11',true,'mu:frost','disabled')",user.id);
    jdbc.update("insert into lily_inbox(owner,entry_id,feed,label) select owner,id,'mu:frost','12' from entries where owner=?",user.id);
    for(int i=0;i<2;i++)news.digest(jdbc.queryForMap("select id,verified_email,email_general+0 general,email_chapters,email_notice_id,email_release_id,0 mask from accounts where id=?",user.id));
    org.mockito.Mockito.verify(mail,org.mockito.Mockito.times(1)).digest(org.mockito.Mockito.eq(email),org.mockito.Mockito.argThat(text->text.contains("Reader replied")&&text.contains("Frost")&&text.contains("12")));
    jdbc.update("delete from lily_inbox where owner=?",user.id);
    jdbc.update("delete from entries where owner=?",user.id);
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
      try {
        profiles.configureCapacity("6");
        profiles.create(new Profiles.Create("extra-reader",secret));
        assertEquals(6,accounts.count());
        jdbc.update("update accounts set joined_on='2035-01-01 00:00:00' where username='extra-reader'");
        var newest=(Map<?,?>)((List<?>)profiles.readers()).getFirst();
        assertEquals("extra-reader",newest.get("username"));
        assertEquals(0,jdbc.queryForObject("select welcome_step from accounts where username='extra-reader'",Integer.class));
        profiles.configureCapacity("2");
        assertEquals(0,profiles.capacity().remaining());
        assertThrows(IllegalArgumentException.class,()->profiles.create(new Profiles.Create("over-limit",secret)));
        assertEquals(6,accounts.count());
      } finally {
        jdbc.update("delete from accounts where username='extra-reader'");
        profiles.configureCapacity("5");
      }
      var owners=jdbc.queryForList("select id from accounts",Long.class);
      var batch=new ArrayList<Object[]>();
      for(long owner:owners)for(int i=1;i<=600;i++){
        String title="Shelf "+owner+" Volume "+i;
        batch.add(new Object[]{owner,title,title.toLowerCase(Locale.ROOT),String.valueOf(i)});
      }
      jdbc.batchUpdate("insert into entries(owner,title,title_key,chapter,sync_state) values(?,?,?,?,'disabled')",batch);
      var measures=new ArrayList<Future<List<Long>>>();
      for(long owner:owners)measures.add(pool.submit(()->{
        var times=new ArrayList<Long>();
        for(int n=0;n<12;n++){
          String prefix="Shelf "+owner+" Volume ";
          long start=System.nanoTime();
          var page=library.list(owner,n%3==0?Map.of("name",prefix+"301"):Map.of("page","1"));
          times.add(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
          assertEquals(n%3==0?1:600,page.total());
          assertFalse(page.rows().isEmpty());
          assertTrue(page.rows().stream().allMatch(row->row.get("title").toString().startsWith(prefix)));
        }
        return times;
      }));
      var times=new ArrayList<Long>();
      for(var result:measures)times.addAll(result.get(90,TimeUnit.SECONDS));
      Collections.sort(times);
      System.out.println("Synthetic owner reads n=60 p50="+times.get(29)+"ms p95="+times.get(56)+"ms");
    }
  }

  @Autowired ReaderTime clock;
  @Autowired com.mangavault.metadata.Catalogue catalogue;

  @Test @org.springframework.security.test.context.support.WithMockUser(username="zone_reader")
  @org.springframework.transaction.annotation.Transactional
  void zoneWithoutGmailAndMinimalDeparture(){
    String secret="LocalOnly9!";
    jdbc.update("insert into accounts(username,password_hash,role,joined_via,joined_on) values('zone_reader',?,'READER','manual',now())",encoder.encode(secret));
    assertEquals("Asia/Tokyo",clock.choose(new ReaderTime.Choice("Asia/Tokyo",true)).get("zone"));
    assertEquals("Asia/Tokyo",clock.choose(new ReaderTime.Choice("Europe/London",true)).get("zone"));
    assertEquals("America/New_York",clock.choose(new ReaderTime.Choice("America/New_York",false)).get("zone"));
    assertThrows(IllegalArgumentException.class,()->clock.choose(new ReaderTime.Choice("Invalid/Region",false)));
    access.remove(new Access.Form(null,null,null,"zone_reader",secret));
    assertEquals(0,jdbc.queryForObject("select count(*) from accounts where username='zone_reader'",Integer.class));
    assertEquals(1,jdbc.queryForObject("""
        select count(*) from account_departures d join notifications n on n.departure_id=d.id
        join accounts a on a.id=n.owner where d.username='zone_reader' and d.joined_via='manual'
         and d.joined_on<=d.deleted_on and a.role='ADMIN'
        """,Integer.class));
  }

  @Test @org.springframework.security.test.context.support.WithMockUser(username="admin")
  @org.springframework.transaction.annotation.Transactional
  void distinctEditionAndStatusAlert() throws Exception {
    long id=accounts.findByUsername("admin").orElseThrow().id;
    String path="/api/account/topics";
    var actor=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");
    mvc.perform(post(path).servletPath(path).with(actor).with(csrf()).contentType("application/json")
        .content("{\"channel\":\"chat\",\"bit\":2,\"enabled\":true}")).andExpect(status().isBadRequest());
    jdbc.update("update accounts set chat_topics=2,verified_email='fixture@example.org' where id=?",id);
    String prefs="/api/account/delivery";
    mvc.perform(post(prefs).servletPath(prefs).with(actor).with(csrf()).contentType("application/json")
        .content("{\"general\":false,\"chapters\":\"off\",\"expectedRevision\":-1}")).andExpect(status().isBadRequest());
    java.util.function.BiFunction<String,String,com.mangavault.metadata.MetadataProvider.Comic> make=(format,status)->
        new com.mangavault.metadata.MetadataProvider.Comic(717181,"Test tale","Other",format,"","","","","","","",2024,status,null,20,"tale");
    catalogue.save(make.apply("manhwa","ongoing"));
    String uid=jdbc.queryForObject("select edition_uid from catalogue where id=717181",String.class);
    jdbc.update("insert into entries(owner,manga,title,title_key,sync_state) values(?,717181,'Test tale','testtale','disabled')",id);
    catalogue.save(make.apply("manhwa","hiatus"));
    catalogue.save(make.apply("manhwa","hiatus"));
    assertEquals(2,jdbc.queryForObject("select count(*) from edition_sources where manga=717181",Integer.class));
    assertEquals(uid,jdbc.queryForObject("select edition_uid from catalogue where id=717181",String.class));
    assertEquals(1,jdbc.queryForObject("select count(*) from notifications where owner=? and topic=2 and chat_ok and not mail_ok and message like 'Test tale%'",Integer.class,id));
    assertThrows(IllegalArgumentException.class,()->catalogue.save(make.apply("novel","finished")));
  }
}
