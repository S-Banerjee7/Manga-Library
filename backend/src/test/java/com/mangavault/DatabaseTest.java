package com.mangavault;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.mangavault.importer.Imports;
import com.mangavault.library.Library;
import com.mangavault.library.Reading;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest(properties = {"vault.metadata=false", "vault.password=integration-test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@org.springframework.test.annotation.DirtiesContext
class DatabaseTest {
  @Container static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

  @DynamicPropertySource
  static void db(DynamicPropertyRegistry r) {
    r.add("spring.datasource.url", mysql::getJdbcUrl);
    r.add("spring.datasource.username", mysql::getUsername);
    r.add("spring.datasource.password", mysql::getPassword);
  }

  // Stop timers before the disposable server is removed, including when another suite follows.
  @AfterAll
  static void stopTimers(@Autowired org.springframework.context.ApplicationContext context) {
    context.getBeansOfType(org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler.class)
        .values().forEach(org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler::shutdown);
  }

  @Autowired MockMvc mvc;
  @Autowired com.mangavault.metadata.ChapterEvidence chapters;
  @Test
  @org.springframework.transaction.annotation.Transactional
  void editionDefaultsAndPersonalChoicesAreIndependent(
      @Autowired com.mangavault.metadata.Destinations destinations,
      @Autowired com.mangavault.metadata.Releases routes,
      @Autowired com.mangavault.metadata.LilySources lily) throws Exception {
    long admin=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    jdbc.update("insert into accounts(username,password_hash,role) values('source-reader','fixture','READER')");
    long reader=jdbc.queryForObject("select id from accounts where username='source-reader'",Long.class);
    long id=library.create(reader,new Library.Add("Lake Editions","",null),"Import");
    long other=library.create(admin,new Library.Add("Lake Editions","",null),"Import");
    String uid=UUID.randomUUID().toString();
    jdbc.update("insert into catalogue(id,title,format,edition_uid) values(948122,'Lake Editions','manga',?)",uid);
    jdbc.update("update entries set manga=948122 where id in (?,?)",id,other);
    String a="https://one.example/chapter/one",b="https://two.example/chapter/first";
    for(String key:List.of("one","two","foreign_lang")){
      var mapping=new LinkedHashMap<String,Object>(Map.of("key",key,"edition",uid,"format","manga","method","json",
          "language",key.equals("foreign_lang")?"fr":"en","remote","book","endpoint","https://"+key.replace('_','-')+".example/book","chapter","{link}","pages",1,"hours",12));
      mapping.put("priority",1);
      mapping.put("bearer",false);
      String config=jsonMapper.writeValueAsString(mapping);
      jdbc.update("insert into source_registry(source_key,edition_uid) values(?,?)",key,uid);
      jdbc.update("insert into source_versions(source_key,config_json,tested) values(?,?,now())",key,config);
      long version=jdbc.queryForObject("select id from source_versions where source_key=?",Long.class,key);
      jdbc.update("update source_registry set state='active',live_id=?,checked=now() where source_key=?",version,key);
      String link=key.equals("one")?a:key.equals("two")?b:"https://foreign-lang.example/1";
      jdbc.update("insert into release_feeds(feed_key,checked,releases,ordered_parts) values(?,now(),?,true)",
          "registry:"+version,jsonMapper.writeValueAsString(List.of(Map.of("label","1","readerUrl",link))));
      if(key.equals("one"))jdbc.update("update catalogue set managed_feed=? where id=948122","registry:"+version);
    }
    var role=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("source-reader").roles("READER");
    String adminPath="/api/admin/sources/948122/destinations";
    mvc.perform(get(adminPath).with(role)).andExpect(status().isForbidden());
    var command=new HashMap<String,String>(Map.of("edition",uid,"revision","0","language","en","stamp","","key","two","label","","confirm","yes"));
    assertThrows(IllegalArgumentException.class,()->destinations.save(reader,948122,true,command));
    var roleAdmin=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");
    var overview=mvc.perform(get(adminPath).with(roleAdmin)).andExpect(status().isOk()).andReturn();
    command.put("stamp",jsonMapper.readTree(overview.getResponse().getContentAsString()).path("stamp").asString());
    destinations.save(admin,948122,true,command);
    assertEquals(b,routes.reader(library.one(reader,id),"1"));
    assertEquals(b,routes.reader(library.one(admin,other),"1"));
    assertThrows(IllegalArgumentException.class,()->destinations.save(admin,948122,true,command));
    var response=mvc.perform(get("/api/library/"+id+"/releases").with(role)).andExpect(status().isOk())
        .andExpect(jsonPath("$.destinations.options.length()").value(2)).andExpect(jsonPath("$.items[0].readerUrl").value(b)).andReturn();
    var panel=jsonMapper.readTree(response.getResponse().getContentAsString()).path("destinations");
    command.put("stamp",panel.path("stamp").asString());
    command.put("revision",Long.toString(panel.path("revision").asLong()));
    command.put("label","1");
    command.put("key","foreign_lang");
    assertThrows(IllegalArgumentException.class,()->destinations.save(reader,id,false,command));
    command.put("key","one");
    assertThrows(IllegalArgumentException.class,()->destinations.save(admin,id,false,command));
    jdbc.update("update source_registry set problem='test outage' where source_key='two'");
    assertThrows(IllegalArgumentException.class,()->destinations.save(reader,id,false,command));
    jdbc.update("update source_registry set problem=null where source_key='two'");
    destinations.save(reader,id,false,command);
    assertThrows(IllegalArgumentException.class,()->destinations.save(reader,id,false,command));
    var book=library.one(reader,id);
    assertEquals(a,routes.reader(book,"1"));
    assertTrue(lily.links(book,"1",false).toString().contains(a));
    assertEquals(a,routes.forDelivery(reader,id,(String)book.get("feed")).getFirst().readerUrl());
    assertEquals(b,routes.reader(library.one(admin,other),"1"));
    assertEquals("",book.get("chapter"));
    var backup=jsonMapper.readValue(portability.export(reader,"json"),com.mangavault.backup.Portability.Backup.class);
    assertNotNull(backup.entries().getFirst().get("reader_destinations"));
    library.remove(reader,id,((Number)book.get("revision")).longValue());
    assertEquals(1,portability.restore(reader,backup));
    long restored=jdbc.queryForObject("select id from entries where owner=?",Long.class,reader);
    assertEquals(a,routes.reader(library.one(reader,restored),"1"));
    jdbc.update("update source_registry set problem='fixture' where source_key='one'");
    assertNull(routes.reader(library.one(reader,restored),"1"));
    jdbc.update("update entries set feed_override='off' where id=?",restored);
    assertNull(routes.reader(library.one(reader,restored),"1"));
  }

  @Autowired com.mangavault.moriarty.Governance policy;

  @Test
  @org.springframework.transaction.annotation.Transactional
  void persistedEnglishLinksAreEditionAndFeedScoped(){
    String uid=UUID.randomUUID().toString(),series=UUID.randomUUID().toString();
    var entry=Map.<String,Object>of("edition_uid",uid,"feed","mu:abc","format","manga");
    String link="https://mangadex.org/chapter/"+UUID.randomUUID();
    var good=new com.mangavault.metadata.ReleaseClient.Release("007.1a","","",link);
    var fake=new com.mangavault.metadata.ReleaseClient.Release("007.1a","","","https://example.org/"+UUID.randomUUID());
    chapters.remember(entry,series,List.of(good,fake));
    assertEquals(List.of(good),chapters.read(entry).items());
    assertNull(chapters.read(Map.of("edition_uid",uid,"feed","mu:xyz")));
    assertNull(chapters.read(Map.of("edition_uid",UUID.randomUUID().toString(),"feed","mu:abc")));
    chapters.remember(entry,series,List.of(new com.mangavault.metadata.ReleaseClient.Release("007.1a","","","https://mangadex.org/chapter/"+UUID.randomUUID())));
    assertTrue(chapters.read(entry).items().isEmpty());
    assertEquals(List.of("007.1a"),chapters.read(entry).conflicts());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void reservationsRespectReviewReserveAndReaderReset(){
    jdbc.update("insert into accounts(username,password_hash,role) values('quota-reader','fixture','READER')");
    long reader=jdbc.queryForObject("select id from accounts where username='quota-reader'",Long.class);
    jdbc.update("update moriarty_control set enabled=1,groq=1,reader_cap=1,daily_cap=2,review_reserve=1");
    jdbc.update("insert into moriarty_reader(owner,external_ok) values(?,true)",reader);
    assertTrue(policy.reserve(reader,"groq",com.mangavault.moriarty.Prompts.SEARCH));
    assertFalse(policy.reserve(reader,"groq",com.mangavault.moriarty.Prompts.REVIEW));
    policy.reset(reader);
    assertFalse(policy.reserve(reader,"groq",com.mangavault.moriarty.Prompts.PICKS));
    assertTrue(policy.reserve(reader,"groq",com.mangavault.moriarty.Prompts.REVIEW));
    policy.reset(reader);
    assertFalse(policy.reserve(reader,"groq",com.mangavault.moriarty.Prompts.REVIEW));
  }
  @Autowired Reading reading;

  @Test void comparisonUsesElapsedCivilDaysAndClampsToShorterMonths(){
    var march=java.time.LocalDate.of(2024,3,1);
    assertEquals(march.minusMonths(1).plusDays(1),com.mangavault.telegram.CalendarReport.comparableEnd(
        march,march.minusMonths(1),march.plusDays(1)));
    assertEquals(java.time.LocalDate.of(2024,2,29),com.mangavault.telegram.CalendarReport.comparableEnd(
        march,march.minusMonths(1),march.plusDays(30)));
    var monday=java.time.LocalDate.of(2026,12,28);
    assertEquals(monday.minusDays(7),com.mangavault.telegram.CalendarReport.comparableEnd(
        monday,monday.minusWeeks(1),monday));
  }
  @Autowired com.mangavault.backup.Portability portability;
  @Autowired tools.jackson.databind.ObjectMapper jsonMapper;

  @Test
  @org.springframework.transaction.annotation.Transactional
  void personalJsonPreservesPausedAndClosedSessions() throws Exception {
    jdbc.update("insert into accounts(username,password_hash,role) select 'pass-reader',password_hash,'READER' from accounts where username='admin'");
    long owner=jdbc.queryForObject("select id from accounts where username='pass-reader'",Long.class);
    long id=library.add(owner,new Library.Add("Hidden Sea","121",null));
    java.util.function.LongSupplier rev=()->jdbc.queryForObject("select revision from entries where id=?",Long.class,id);
    library.move(owner,new Library.Step(id,rev.getAsLong(),"set","122",null),"Website");
    library.move(owner,new Library.Step(id,rev.getAsLong(),"undo","",null),"Website");
    for(String end:List.of("partial","pause")){
      String uid=UUID.randomUUID().toString();
      reading.apply(owner,id,new Reading.Command(rev.getAsLong(),"start",null,"0","121",true,true,uid),"Website");
      for(String action:List.of("read",end))
        reading.apply(owner,id,new Reading.Command(rev.getAsLong(),action,uid,"12.5a","121",true,true,UUID.randomUUID().toString()),"Website");
    }
    var b=jsonMapper.readValue(portability.export(owner,"json"),com.mangavault.backup.Portability.Backup.class);
    assertEquals(2,b.sessions().size());
    var totals=reading.lifetime(owner).get("activity");
    library.remove(owner,id,rev.getAsLong());
    assertEquals(1,portability.restore(owner,b));
    long restored=jdbc.queryForObject("select id from entries where owner=?",Long.class,owner);
    var sessions=reading.passes(owner,restored);
    assertEquals("paused",sessions.getFirst().get("phase"));
    assertEquals("partial",sessions.getLast().get("phase"));
    assertEquals(totals,reading.lifetime(owner).get("activity"));
    var copy=jsonMapper.readValue(portability.export(owner,"json"),com.mangavault.backup.Portability.Backup.class);
    for(var key:List.of("event_uid","session_uid","report_day","report_zone","reverses","undone","current_label","activity_basis","credit_labels"))
      assertEquals(b.history().stream().map(h->h.get(key)).toList(),copy.history().stream().map(h->h.get(key)).toList());
    for(var key:List.of("uid","phase","current_label","started","closed"))
      assertEquals(b.sessions().stream().map(h->h.get(key)).toList(),copy.sessions().stream().map(h->h.get(key)).toList());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void frozenDatesAndSeparateSessions() {
    long user=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    long id=library.add(user,new Library.Add("Quiet Gate","0",null));
    java.util.function.LongSupplier revision=()->jdbc.queryForObject("select revision from entries where id=?",Long.class,id);
    java.util.function.Supplier<java.math.BigDecimal> activity=()->new java.math.BigDecimal(
        ((Map<?,?>)reading.lifetime(user).get("activity")).get("total").toString());
    var baseline=activity.get();
    for(String next:List.of("50","20","21","50","51"))
      library.move(user,new Library.Step(id,revision.getAsLong(),"set",next,null),"Website");
    assertEquals(81,library.history(user,id).stream().filter(h->"manual".equals(h.get("source")))
        .map(h->com.mangavault.metadata.Releases.forwardGain((String)h.get("previous"),(String)h.get("current_label")))
        .reduce(java.math.BigDecimal.ZERO,java.math.BigDecimal::add).intValueExact());
    assertEquals(51,activity.get().subtract(baseline).intValueExact());
    library.move(user,new Library.Step(id,revision.getAsLong(),"undo","",null),"Telegram");
    assertEquals(50,activity.get().subtract(baseline).intValueExact());
    assertNotNull(library.history(user,id).getFirst().get("reverses"));
    library.move(user,new Library.Step(id,revision.getAsLong(),"correct","200",null),"Website");
    String uid=UUID.randomUUID().toString();
    reading.apply(user,id,new Reading.Command(revision.getAsLong(),"start",null,"0","200",true,true,uid),"Website");
    var labels=List.of("75","210").iterator();
    for(String action:List.of("read","pause","resume","extend","read","full"))
      reading.apply(user,id,new Reading.Command(revision.getAsLong(),action,uid,
          "read".equals(action)?labels.next():"","210",true,true,UUID.randomUUID().toString()),"Telegram");
    assertEquals(260,activity.get().subtract(baseline).intValueExact());
    assertEquals("full",reading.passes(user,id).getFirst().get("phase"));
    assertEquals("200",reading.passes(user,id).getFirst().get("original_target"));
    assertEquals("200",library.one(user,id).get("chapter"));
    assertEquals(0,jdbc.queryForObject("select count(*) from history where entry_id=? and report_day is null",Integer.class,id));
  }

  @Test
  void exportContract() throws Exception {
    var auth=mvc.perform(post("/api/login").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
        .param("username","admin").param("password","integration-test-only")).andExpect(status().isNoContent()).andReturn();
    var session=(org.springframework.mock.web.MockHttpSession)auth.getRequest().getSession(false);
    var response=mvc.perform(get("/v3/api-docs").session(session)).andExpect(status().isOk()).andReturn().getResponse();
    var bytes=response.getContentAsByteArray();
    java.nio.file.Files.write(java.nio.file.Path.of("target/openapi.json"),bytes);
  }

  @Autowired com.mangavault.telegram.TelegramBot telegram;

  @Test
  @org.springframework.transaction.annotation.Transactional
  void forwardedNotesAndSharedAlerts() {
    jdbc.update("insert into accounts(username,password_hash,role) values('sample-reader','fixture','USER')");
    long owner=jdbc.queryForObject("select id from accounts where username='sample-reader'",Long.class);
    telegram.handle(1,550,876,"/start "+telegram.issue(owner));
    for(String command:List.of("/unlink","/backup","/dbstatus"))
      assertTrue(telegram.handle(1,551+List.of("/unlink","/backup","/dbstatus").indexOf(command),876,command).toString().contains("administrators"));
    assertTrue(telegram.handle(1,554,876,"/search").toString().contains("/search Garden"));
    String raw="Ode of the Sky ❞\n➥ ᴄʜᴀᴘᴛᴇʀ 021 ᴜᴘʟᴏᴀᴅᴇᴅ\n➥ Read here";
    String prompt=telegram.handle(1,555,876,raw).toString();
    assertTrue(prompt.contains("Title not found") && prompt.contains("Ode of the Sky") && prompt.contains("Chapter 21"));
    assertEquals(0,library.list(owner,Map.of()).total());
    String code=jdbc.queryForObject("select pending_code from telegram_links where chat_id=876",String.class);
    telegram.handle(1,556,876,"/newtitle "+code);
    var row=library.list(owner,Map.of("name","Ode of Sky")).rows().getFirst();
    assertEquals("Ode of the Sky",row.get("title"));
    assertEquals("21",row.get("chapter"));
    assertEquals("Telegram",library.history(owner,null).getFirst().get("origin"));
    assertTrue(telegram.handle(1,557,876,"/alerts").toString().contains("Full library"));
    telegram.handle(1,558,876,"/track "+row.get("id"));
    telegram.handle(1,559,876,"/alert 4");
    assertTrue(telegram.handle(1,560,876,"/latest").toString().contains("Ode of the Sky"));
    telegram.handle(1,561,876,"/alert 8");
    assertEquals(8,jdbc.queryForObject("select alerts from lily_preferences where owner=?",Integer.class,owner));
    for(int i=0;i<9;i++)library.add(owner,new Library.Add("Book "+i,"",null));
    assertTrue(telegram.handle(1,562,876,"/library").toString().contains("Next →"));
    assertTrue(telegram.handle(1,563,876,"/library 1").toString().contains("Previous"));
    var listing=telegram.handle(1,674,876,"/status").toString();
    assertTrue(listing.contains("Cancel")&&listing.contains("/status page:1"));
    assertTrue(telegram.handle(1,675,876,"/status page:1").toString().contains("Page 2"));
    assertTrue(telegram.handle(1,676,876,"/status #"+row.get("id")).toString().contains("Cancel"));
    assertTrue(telegram.handle(1,677,876,"/dismiss").toString().contains("Menu closed"));
    assertTrue(telegram.handle(1,564,876,"/export").toString().contains("JSON"));
    assertTrue(telegram.handle(1,565,876,"/export json").toString().contains("private notes"));
    assertTrue(telegram.handle(1,566,876,"/sendfile bad").toString().contains("expired"));
    var intro=telegram.handle(1,568,876,"/start").get("text").toString();
    assertFalse(intro.contains("December 2026"));
    assertEquals(com.mangavault.common.Characters.lilyReply(),telegram.handle(1,678,876,"/birthday").get("text"));
    assertTrue(intro.contains("Lily")&&!intro.contains("/search title"));
    long book=((Number)row.get("id")).longValue();
    String log="/reread #"+book+"@"+library.one(owner,book).get("revision")+" report 79 / 58";
    telegram.handle(1,979,876,log);
    var logged=library.history(owner,book).getFirst();
    assertEquals("reported",logged.get("activity_basis"));
    assertEquals(58,((Number)logged.get("active_gain")).intValue());
    assertEquals("Telegram",logged.get("origin"));
    telegram.handle(1,980,876,log);
    assertEquals(logged.get("event_uid"),library.history(owner,book).getFirst().get("event_uid"));
    assertFalse(telegram.handle(1,569,876,"/help").toString().contains("/dbstatus"));
    jdbc.update("update accounts set role='MODERATOR' where id=?",owner);
    assertTrue(telegram.handle(1,570,876,"/help").toString().contains("/dbstatus"));
    assertTrue(telegram.handle(1,571,876,"/dbstatus").toString().contains("Database connected"));
    assertTrue(telegram.handle(1,572,876,"/backup").toString().contains("administrators"));
    assertTrue(telegram.handle(1,573,876,"/unlink").toString().contains("administrators"));
    telegram.handle(1,567,876,"/cancel");
    assertNull(jdbc.queryForObject("select export_nonce from telegram_links where chat_id=876",String.class));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void unverifiedChatsNeverReceiveTheIntroductionOrButtons(){
    String prompt="🔐 Please verify your account to continue.";
    long update=700;
    for(String raw:List.of("/birthday","/start","/start@Bot","/menu","/help","/library","/dbstatus","/link bad","/start "+"f".repeat(32),"Test Garden 11")){
      var reply=telegram.handle(5,update++,654,raw);
      assertEquals(prompt,reply.get("text"));
      assertFalse(reply.containsKey("reply_markup"));
    }
    long owner=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    var welcome=telegram.handle(5,update++,654,"/start "+telegram.issue(owner));
    assertTrue(welcome.get("text").toString().contains("Lily"));
    assertTrue(welcome.containsKey("reply_markup"));
    jdbc.update("update telegram_links set paused=true where chat_id=654");
    assertEquals(prompt,telegram.handle(5,update++,654,"/start").get("text"));
    jdbc.update("update telegram_links set paused=false where chat_id=654");
    jdbc.update("insert into lily_preferences(owner,blocked) values(?,true) on duplicate key update blocked=true",owner);
    assertEquals(prompt,telegram.handle(5,update++,654,"/help").get("text"));
    jdbc.update("update lily_preferences set blocked=false where owner=?",owner);
    jdbc.update("update accounts set banned=true where id=?",owner);
    assertEquals(prompt,telegram.handle(5,update,654,"/library").get("text"));
  }

  @Test
  void telegramProgressAndLinkLifecycle() throws Exception {
    mvc.perform(post("/api/telegram/webhook").contentType("application/json").content("{}"))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/telegram")).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/telegram/link")).andExpect(status().isForbidden());
    long owner = jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    String code = telegram.issue(owner);
    try {
      assertTrue(telegram.handle(1,1,123,"/start "+code).get("text").toString().contains("connected"));
      assertFalse(telegram.handle(1,2,456,"/start "+code).get("text").toString().contains("connected"));
      long id = library.add(owner,new Library.Add("Test Garden","41",null));
      String ref = "#"+id;
      assertTrue(telegram.handle(1,3,123,"/progress Test Garden").toString().contains("Read 41"));
      assertFalse(telegram.handle(1,4,456,"/progress "+ref).toString().contains("Read 41"));
      assertTrue(telegram.handle(1,8011,123,"/session "+ref).toString().contains("Start session"));
      assertTrue(telegram.handle(1,8012,123,"/begin "+ref).toString().contains("Session started"));
      assertTrue(telegram.handle(1,8013,123,"Finished 3 more").toString().contains("41 → 44"));
      assertEquals("41",library.one(owner,id).get("chapter"));
      assertTrue(telegram.handle(1,8014,123,"/why "+ref).toString().contains("Alert settings"));
      assertTrue(telegram.handle(1,8015,123,"/forgotten").toString().contains("Back"));
      assertTrue(telegram.handle(1,8016,123,"/endsession").toString().contains("ended"));
      assertTrue(telegram.handle(1,8017,123,"Finished 3 more").toString().contains("/session"));
      assertTrue(telegram.handle(1,8018,123,"Test Garden 47\nNot Matched 15").toString().contains("Save 1"));
      assertEquals("41",library.one(owner,id).get("chapter"));
      telegram.handle(1,5,123,"/read Test Garden 45.10");
      assertEquals("41",library.one(owner,id).get("chapter"));
      String draft=jdbc.queryForObject("select pending_code from telegram_links where owner=?",String.class,owner);
      telegram.handle(1,105,123,"/save "+draft);
      assertEquals("45.10",library.one(owner,id).get("chapter"));
      assertTrue(telegram.handle(1,600,123,"Test Garden 41").toString().contains("left it there"));
      assertNull(jdbc.queryForObject("select pending_code from telegram_links where owner=?",String.class,owner));
      assertTrue(telegram.handle(1,601,123,"/read "+ref+" 41").toString().contains("Move back"));
      assertTrue(telegram.handle(1,6,123,"/undo "+ref).toString().contains("Confirm undo"));
      assertEquals("45.10",library.one(owner,id).get("chapter"));
      telegram.handle(1,602,123,"/save "+jdbc.queryForObject("select pending_code from telegram_links where owner=?",String.class,owner));
      var row = library.one(owner,id);
      assertEquals("41",row.get("chapter"));
      String plus = "/plus "+id+" "+row.get("revision");
      telegram.handle(1,7,123,plus);
      assertTrue(telegram.handle(1,7,123,plus).isEmpty());
      String next=jdbc.queryForObject("select pending_code from telegram_links where owner=?",String.class,owner);
      telegram.handle(1,107,123,"/save "+next);
      assertThrows(IllegalStateException.class,()->telegram.handle(1,8,123,plus));
      assertEquals("42",library.one(owner,id).get("chapter"));
      telegram.handle(1,9,123,"/remove "+ref);
      String nonce = jdbc.queryForObject("select remove_nonce from telegram_links where owner=?",String.class,owner);
      assertEquals("42",library.one(owner,id).get("chapter"));
      telegram.handle(1,10,123,"/confirm "+nonce);
      assertEquals(0,jdbc.queryForObject("select count(*) from entries where id=?",Integer.class,id));
      telegram.handle(1,11,123,"/add Test Garden");
      assertTrue(telegram.handle(1,12,123,"/search Garden").toString().contains("Test Garden"));
      String second=telegram.issue(owner);
      telegram.handle(1,110,456,"/start "+second);
      assertThrows(IllegalArgumentException.class,()->telegram.issue(owner));
      assertTrue(telegram.handle(1,111,456,"[ch078] Test Garden.pdf").toString().contains("78"));
      telegram.handle(1,112,456,"/cancel");
      assertTrue(telegram.handle(1,113,456,"Test Garden\\n[Chapter 21] Updated".replace("\\n","\n")).toString().contains("21"));
      assertTrue(telegram.handle(1,13,123,"/unlink").toString().contains("Disconnect this chat?"));
      String cancelCode=jdbc.queryForObject("select remove_nonce from telegram_links where chat_id=123",String.class);
      assertTrue(telegram.handle(1,9011,456,"/unlink "+cancelCode).toString().contains("expired"));
      telegram.handle(1,9012,123,"/cancel");
      assertTrue(telegram.handle(1,9013,123,"/unlink "+cancelCode).toString().contains("expired"));
      assertTrue(telegram.handle(1,9014,123,"/search Garden").toString().contains("Test Garden"));
      telegram.handle(1,9015,123,"/unlink");
      String stale=jdbc.queryForObject("select remove_nonce from telegram_links where chat_id=123",String.class);
      jdbc.update("update telegram_links set remove_until=timestampadd(minute,-1,now()) where chat_id=123");
      assertTrue(telegram.handle(1,9016,123,"/unlink "+stale).toString().contains("expired"));
      jdbc.update("insert into release_feeds(feed_key,problem) values('nu:unused-test','old')");
      try {
        assertTrue(telegram.handle(1,9017,123,"/admin").toString().contains("unused · cached only"));
      } finally { jdbc.update("delete from release_feeds where feed_key='nu:unused-test'"); }
      telegram.handle(1,9018,123,"/unlink");
      String unlinkCode=jdbc.queryForObject("select remove_nonce from telegram_links where chat_id=123",String.class);
      assertTrue(telegram.handle(1,9019,123,"/unlink "+unlinkCode).toString().contains("Disconnected"));
      assertTrue(telegram.handle(1,114,456,"/search Garden").toString().contains("Test Garden"));
      assertFalse(telegram.handle(1,115,123,"/start").toString().contains("MangaVault"));
      assertFalse(telegram.handle(1,14,123,"/search Garden").toString().contains("Test Garden"));
    } finally {
      jdbc.update("delete from telegram_links where owner=?",owner);
      jdbc.update("delete from entries where owner=? and title='Test Garden'",owner);
    }
  }

  @Autowired Library library;
  @Autowired Imports imports;
  @Autowired JdbcTemplate jdbc;

  @Autowired com.mangavault.metadata.Catalogue catalogue;

  @Test
  void mergeProviderRecordsWithoutLosingMarks() {
    long owner = jdbc.queryForObject("select id from accounts where username='admin'", Long.class);
    var positive =
        new com.mangavault.metadata.MetadataProvider.Comic(
            1234,
            "Orchid",
            "",
            "manhwa",
            "Action",
            "Maps",
            "",
            "",
            "Synopsis",
            "",
            "",
            null,
            null,
            null,
            null,
            "abc");
    long negative = -Long.parseLong("abc", 36);
    jdbc.update(
        "insert into catalogue(id,title,format,mu_id) values(?, 'Orchid','manhwa','abc')",
        negative);
    jdbc.update("insert into catalogue(id,title,format) values(1234,'Orchid','manhwa')");
    jdbc.update(
        "insert into reader_marks(owner,manga,bookmark,favorite)"
            + " values(?,?,true,false),(?,1234,false,true)",
        owner,
        negative,
        owner);
    catalogue.storeForDiscovery(positive);
    assertEquals(1234L, catalogue.canonical(negative));
    assertEquals(
        1L,
        jdbc.queryForObject(
            "select count(*) from reader_marks where owner=? and manga=1234 and bookmark and"
                + " favorite",
            Long.class,
            owner));
    assertEquals(
        0L, jdbc.queryForObject("select count(*) from catalogue where id=?", Long.class, negative));
  }

  @Test
  void protectedRoutes() throws Exception {
    mvc.perform(get("/api/library")).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/library")).andExpect(status().isForbidden());
  }

  @Test
  void revisionAndRollback() throws Exception {
    long owner = jdbc.queryForObject("select id from accounts where username='admin'", Long.class);
    var rows = imports.preview(owner, new Imports.Input("Solo leveling 121\n86 12", "txt"));
    long job = imports.start(owner, new Imports.Batch(rows, "keep"));
    await(job, "done");
    long id = jdbc.queryForObject("select id from entries where title='Solo leveling'", Long.class);
    var step = new Library.Step(id, 0, "add", null, 1);
    library.move(owner, step);
    assertThrows(IllegalStateException.class, () -> library.move(owner, step));
    imports.control(owner, job, "rollback");
    await(job, "reversed");
    assertEquals("122", library.one(owner, id).get("chapter"));
    assertEquals(1, library.list(owner, Map.of()).total());
  }

  void await(long id, String state) throws Exception {
    for (int i = 0; i < 100; i++) {
      if (state.equals(jdbc.queryForObject("select state from jobs where id=?", String.class, id)))
        return;
      Thread.sleep(100);
    }
    fail("Timed out waiting for " + state);
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void publishedRangeIgnoresReadingProgress() {
    long owner = jdbc.queryForObject("select id from accounts where username='admin'", Long.class);
    for (String label : List.of("20", "45a", "48-50", "51", "unknown")) {
      long id = library.add(owner, new Library.Add("RangeCase " + label, "99", null));
      jdbc.update("update entries set feed_override=? where id=?", "local:" + id, id);
      if (!label.equals("unknown"))
        jdbc.update("insert into release_feeds(feed_key,latest,listed_label,ordered_parts) values(?,?,?,true)",
            "local:" + id, label, label.equals("48-50") ? "50" : label);
    }
    assertEquals(1, library.list(owner, Map.of("name","RangeCase","maxPublished","20")).total());
    assertEquals(2, library.list(owner, Map.of("name","RangeCase","minPublished","50")).total());
    var range = library.list(owner, Map.of("name","RangeCase","minPublished","45",
        "maxPublished","50","sort","Published chapters","size","1"));
    assertEquals(2, range.total());
    assertEquals("50", range.rows().getFirst().get("latest"));
    assertThrows(IllegalArgumentException.class, () ->
        library.list(owner, Map.of("minPublished","50","maxPublished","45")));
  }

  @Autowired com.mangavault.recommendation.RecommendationProvider ranking;

  @Test
  @org.springframework.transaction.annotation.Transactional
  void picksExcludeSeenTitlesBeforeRankingAndRespectFormat() {
    long owner = jdbc.queryForObject("select id from accounts where username='admin'", Long.class);
    for (long id=7200;id<7235;id++)
      jdbc.update("insert into catalogue(id,title,format) values(?,?,'novel')",id,"Garden Story "+id);
    jdbc.update("insert into catalogue(id,title,format) values(7199,'Novel seed','novel')");
    jdbc.update("insert into feedback(owner,manga,reaction) values(?,7199,'like')",owner);
    var first = ranking.batch(owner,"novel",List.of());
    assertEquals(31,first.size());
    var seen = first.stream().limit(30).map(row->((Number)row.get("id")).longValue()).toList();
    var next = ranking.batch(owner,"novel",seen);
    assertTrue(next.size()>=5);
    for (var row : next) {
      assertEquals("novel",row.get("format"));
      assertFalse(seen.contains(((Number)row.get("id")).longValue()));
    }
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void catalogueCanExceedFeedWithoutInventingReleasesOrChangingProgress() {
    long owner = jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    jdbc.update("insert into catalogue(id,title,format,total,mu_id) values(7100,'Spring Seas','manhwa',412,'springseas')");
    long id = library.add(owner,new Library.Add("Spring Seas","411",7100L));
    jdbc.update("insert into release_feeds(feed_key,latest,listed_label,ordered_parts) values('mu:springseas','396-397','397',true)");
    var entry = library.list(owner,Map.of("name","Spring Seas","minPublished","412","maxPublished","412")).rows().getFirst();
    assertEquals(true,entry.get("catalogue_ahead"));
    assertEquals("397",entry.get("latest"));
    assertEquals("411",entry.get("chapter"));
    jdbc.update("update catalogue set total=395 where id=7100");
    assertEquals(false,library.one(owner,id).get("catalogue_ahead"));
    assertEquals(1,library.list(owner,Map.of("name","Spring Seas","minPublished","397")).total());
    jdbc.update("update entries set feed_override='off' where id=?",id);
    assertEquals(0,library.list(owner,Map.of("name","Spring Seas","minPublished","1")).total());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void unreadIsNotZeroAndSearchPrefersExactTitles() {
    long owner = jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    long id=library.add(owner,new Library.Add("Winter Levelling","",null));
    library.add(owner,new Library.Add("Winter Levelling Again","0",null));
    assertEquals(1,library.list(owner,Map.of("q","Winter","unread","true")).total());
    assertEquals(1,library.list(owner,Map.of("q","Winter Levelling")).total());
    assertEquals(id,((Number)library.list(owner,Map.of("q","Winter Leveling")).rows().getFirst().get("id")).longValue());
    assertEquals(2,library.list(owner,Map.of("q","Winter","coverage","No listed release")).total());
  }

  @Autowired com.mangavault.telegram.LilyNews news;
  @Autowired com.mangavault.telegram.LilyReports reports;
  @Test
  @org.springframework.transaction.annotation.Transactional
  void inboxIgnoresFirstObservationLagCorrectionsAndRereads() {
    long user=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    long id=library.add(user,new Library.Add("Cloud Coast","12",null));
    jdbc.update("update entries set feed_override='mu:coast' where id=?",id);
    jdbc.update("insert into release_feeds(feed_key,latest,listed_label,ordered_parts) values('mu:coast','9','9',true)");
    news.collect();
    for(String label:List.of("11","13","10","13")) {
      jdbc.update("update release_feeds set listed_label=? where feed_key='mu:coast'",label);
      news.collect();
    }
    assertEquals(List.of("13"),jdbc.queryForList("select label from lily_inbox where entry_id=?",String.class,id));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void verifiedListAfterReportDoesNotRecreditTheSamePass() throws Exception {
    jdbc.update("insert into accounts(username,password_hash,role) values('late-coverage','fixture','USER')");
    long owner=jdbc.queryForObject("select id from accounts where username='late-coverage'",Long.class);
    long id=library.create(owner,new Library.Add("Late evidence","100",null),"Import");
    library.move(owner,new Library.Step(id,0,"report","158",58),"Website");
    var original=library.history(owner,id).getFirst();
    String key="dex:"+UUID.randomUUID();
    var items=new java.util.ArrayList<Map<String,String>>();
    for(int i=160;i>0;i--)
      items.add(Map.of("label",""+i,"readerUrl","https://mangadex.org/chapter/"+UUID.randomUUID()));
    jdbc.update("insert into release_feeds(feed_key,checked,releases,ordered_parts) values(?,now(),?,true)",key,jsonMapper.writeValueAsString(items));
    jdbc.update("update entries set feed_override=? where id=?",key,id);
    library.move(owner,new Library.Step(id,1,"set","160",null),"Telegram");
    var events=library.history(owner,id);
    for(String k:List.of("event_uid","report_day","report_zone","active_gain","activity_basis","origin"))
      assertEquals(original.get(k),events.get(1).get(k));
    assertEquals("verified",events.getFirst().get("activity_basis"));
    var totals=(Map<?,?>)reading.lifetime(owner).get("activity");
    assertEquals(58,((Number)totals.get("reported")).intValue());
    assertEquals(2,((Number)totals.get("verified")).intValue());
    assertEquals(60,((Number)totals.get("total")).intValue());
    library.move(owner,new Library.Step(id,2,"correct","120",null),"Website");
    assertEquals(20,((Number)((Map<?,?>)reading.lifetime(owner).get("activity")).get("total")).intValue());
    library.move(owner,new Library.Step(id,3,"undo","",null),"Telegram");
    assertEquals(totals,reading.lifetime(owner).get("activity"));
  }

  @Test
  void activeReaderLockWinsAgainstInactivitySweep(
      @Autowired org.springframework.transaction.support.TransactionTemplate tx) throws Exception {
    String name="hold-"+UUID.randomUUID().toString().substring(0,8);
    jdbc.update("insert into accounts(username,password_hash,role) values(?,'fixture','READER')",name);
    long user=jdbc.queryForObject("select id from accounts where username=?",Long.class,name);
    try(var executor=java.util.concurrent.Executors.newSingleThreadExecutor()){
      long id=library.create(user,new Library.Add("Active lock","100",null),"Website");
      long other=library.create(user,new Library.Add("Idle control","10",null),"Website");
      jdbc.update("update entries set status='Reading',last_read=timestampadd(month,-4,now()),status_since=null where owner=?",user);
      tx.executeWithoutResult(status->{
        library.lock(user,id,0);
        var sweep=executor.submit(()->tx.executeWithoutResult(otherTx->{
          library.holdInactive();
          assertEquals("On Hold",library.one(user,other).get("status"));
          otherTx.setRollbackOnly();
        }));
        try{sweep.get(15,java.util.concurrent.TimeUnit.SECONDS);}
        catch(Exception failure){throw new AssertionError("A locked title must not stall the sweep",failure);}
        library.move(user,new Library.Step(id,0,"report","101",1),"Telegram");
      });
      tx.executeWithoutResult(status->{
        library.holdInactive();
        assertEquals("Reading",library.one(user,id).get("status"));
        assertEquals("101",library.one(user,id).get("chapter"));
        assertEquals("On Hold",library.one(user,other).get("status"));
        status.setRollbackOnly();
      });
    }finally{
      jdbc.update("delete from entries where owner=?",user);
      jdbc.update("delete from accounts where id=? and username=?",user,name);
    }
  }

  @Test
  void twoReadersOfTheSameRevisionCanAwardOnlyOneInterval() throws Exception {
    String name="race-"+UUID.randomUUID().toString().substring(0,8);
    jdbc.update("insert into accounts(username,password_hash,role) values(?,'fixture','READER')",name);
    long user=jdbc.queryForObject("select id from accounts where username=?",Long.class,name);
    try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)){
      long id=library.create(user,new Library.Add("Race fixture","100",null),"Website");
      var start=new java.util.concurrent.CyclicBarrier(2);
      var attempts=new ArrayList<java.util.concurrent.Future<Boolean>>();
      for(String channel:List.of("Website","Telegram")){
        attempts.add(executor.submit(()->{
          start.await(10,java.util.concurrent.TimeUnit.SECONDS);
          try{
            library.move(user,new Library.Step(id,0,"report","158",58),channel);
            return true;
          }catch(IllegalStateException stale){return false;}
        }));
      }
      int committed=0;
      for(var attempt:attempts)if(attempt.get(30,java.util.concurrent.TimeUnit.SECONDS))committed++;
      assertEquals(1,committed);
      assertEquals(1,library.history(user,id).stream().filter(h->"reported".equals(h.get("activity_basis"))).count());
      assertEquals(58,((Number)((Map<?,?>)reading.lifetime(user).get("activity")).get("total")).intValue());
    }finally{
      jdbc.update("delete from entries where owner=?",user);
      jdbc.update("delete from accounts where id=? and username=?",user,name);
    }
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void unresolvedSpecialReportReversesOnlyTheDifferenceAndUndoRestoresItsDay(){
    long owner=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    long id=library.create(owner,new Library.Add("Special report","",null),"Import");
    library.move(owner,new Library.Step(id,0,"report","Winter special",8),"Telegram");
    jdbc.update("update history set report_day='2024-01-03' where entry_id=? and active_gain=8",id);
    assertNotNull(library.clarification(owner,id,1,null,"Spring extra"));
    library.move(owner,new Library.Step(id,1,"correct","Spring extra",5),"Website");
    var row=library.history(owner,id).get(1);
    assertEquals(5,((Number)row.get("active_gain")).intValue());
    assertEquals("reported",row.get("activity_basis"));
    assertEquals("2024-01-03",row.get("report_day").toString());
    assertEquals("Winter special",row.get("current_label"));
    library.move(owner,new Library.Step(id,2,"undo","",null),"Telegram");
    assertEquals("Winter special",library.one(owner,id).get("chapter"));
    assertEquals(8,jdbc.queryForObject("select active_gain from history where entry_id=? and report_day='2024-01-03'",Integer.class,id));
    assertEquals(0,jdbc.queryForObject("select count(*) from chapters where entry_id=?",Integer.class,id));
    assertThrows(IllegalArgumentException.class,()->library.move(owner,new Library.Step(id,3,"correct","Spring extra",9)));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void sourceResolvesSpecialAndLaterRenamesCannotRepriceUndo() throws Exception {
    long owner=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    long id=library.create(owner,new Library.Add("Special evidence","",null),"Import");
    library.move(owner,new Library.Step(id,0,"report","Winter special",8),"Website");
    String key="dex:"+UUID.randomUUID();
    var items=new ArrayList<Map<String,String>>();
    for(String label:List.of("Winter special","3b","3a","Spring extra","2.5","1","0","Prologue"))
      items.add(Map.of("label",label,"readerUrl","https://mangadex.org/chapter/"+UUID.randomUUID()));
    jdbc.update("insert into release_feeds(feed_key,checked,releases,ordered_parts) values(?,now(),?,true)",key,jsonMapper.writeValueAsString(items));
    jdbc.update("update entries set feed_override=? where id=?",key,id);
    assertNull(library.clarification(owner,id,1,null,"Spring extra"));
    library.move(owner,new Library.Step(id,1,"correct","Spring extra",null),"Telegram");
    var h=library.history(owner,id);
    assertEquals("reported",h.get(1).get("activity_basis"));
    assertEquals(5,((Number)h.get(1).get("active_gain")).intValue());
    assertTrue(h.getFirst().get("credit_labels").toString().contains("Spring extra"));
    Collections.reverse(items);
    items.set(4,Map.of("label","Renamed","readerUrl",items.get(4).get("readerUrl")));
    jdbc.update("update release_feeds set releases=? where feed_key=?",jsonMapper.writeValueAsString(items),key);
    library.move(owner,new Library.Step(id,2,"undo","",null),"Website");
    assertEquals(8,((Number)library.history(owner,id).get(2).get("active_gain")).intValue());
    assertEquals("Winter special",library.one(owner,id).get("chapter"));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void lilySpecialClarificationAndRestoredCorrectionUndo() throws Exception {
    jdbc.update("insert into accounts(username,password_hash,role) values('receipt-reader','fixture','USER')");
    long owner=jdbc.queryForObject("select id from accounts where username='receipt-reader'",Long.class);
    long id=library.create(owner,new Library.Add("Receipt edition","",null),"Import");
    telegram.handle(1,31000,981,"/start "+telegram.issue(owner));
    String cmd="/reread #"+id+"@";
    telegram.handle(1,31001,981,cmd+"0 report Winter special / 8");
    var question=telegram.handle(1,31002,981,cmd+"1 fix Spring extra");
    assertTrue(question.toString().contains("0 to 8"));
    assertEquals("Winter special",library.one(owner,id).get("chapter"));
    var response=telegram.handle(1,31003,981,cmd+"1 fix Spring extra / 5");
    assertTrue(response.toString().contains("Undo"));
    assertEquals(5,((Number)library.history(owner,id).get(1).get("active_gain")).intValue());
    var backup=jsonMapper.readValue(portability.export(owner,"json"),com.mangavault.backup.Portability.Backup.class);
    library.remove(owner,id,2);
    assertEquals(1,portability.restore(owner,backup));
    long restored=jdbc.queryForObject("select id from entries where owner=?",Long.class,owner);
    long revision=jdbc.queryForObject("select revision from entries where id=?",Long.class,restored);
    library.move(owner,new Library.Step(restored,revision,"undo",null,null),"Website");
    assertEquals("Winter special",library.one(owner,restored).get("chapter"));
    assertEquals(8,((Number)((Map<?,?>)reading.lifetime(owner).get("activity")).get("reported")).intValue());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void startingChapterCanItselfBeReadAndUndoIsPassLocal() {
    long owner=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    long id=library.create(owner,new Library.Add("Inclusive reread","105",null),"Import");
    String uid=UUID.randomUUID().toString();
    reading.apply(owner,id,new Reading.Command(0,"start",null,"20","105",false,false,uid),"Website");
    reading.apply(owner,id,new Reading.Command(1,"read",uid,"20",null,false,false,UUID.randomUUID().toString()),"Telegram");
    assertEquals(1,((Number)library.history(owner,id).getFirst().get("active_gain")).intValue());
    reading.apply(owner,id,new Reading.Command(2,"undo",uid,null,null,false,false,UUID.randomUUID().toString()),"Website");
    assertEquals("105",library.one(owner,id).get("chapter"));
    assertEquals(0,jdbc.queryForObject("select count(*) from history where entry_id=? and active_gain>0 and not undone",Integer.class,id));
  }

  private record PrefixFixture(long reader,long entry,String key,List<Map<String,String>> units) {}

  private PrefixFixture linkedPass() throws Exception {
    jdbc.update("insert into accounts(username,password_hash,role) values('prefix-pass','fixture','USER')");
    long reader=jdbc.queryForObject("select id from accounts where username='prefix-pass'",Long.class);
    long id=library.create(reader,new Library.Add("Four chapters","",null),"Import");
    String key="dex:"+UUID.randomUUID();
    var units=new ArrayList<Map<String,String>>();
    for(String label:List.of("A","B","C","D")){
      jdbc.update("insert into chapters(entry_id,label,is_read,sort_no) values(?,?,false,?)",id,label,units.size()+1);
      units.add(Map.of("label",label,"readerUrl","https://mangadex.org/chapter/"+UUID.randomUUID()));
    }
    jdbc.update("insert into release_feeds(feed_key,checked,releases,ordered_parts) values(?,now(),?,true)",key,
        jsonMapper.writeValueAsString(List.of(units.get(3),units.get(2),units.get(1),units.get(0))));
    jdbc.update("update entries set feed_override=? where id=?",key,id);
    return new PrefixFixture(reader,id,key,units);
  }

  private void assertPrefix(PrefixFixture f,String position,int count){
    assertEquals(position,library.one(f.reader(),f.entry()).get("chapter"));
    assertEquals(List.of("A","B","C","D").subList(0,count),jdbc.queryForList(
        "select label from chapters where entry_id=? and is_read order by sort_no",String.class,f.entry()));
    var totals=(Map<?,?>)reading.lifetime(f.reader()).get("activity");
    assertEquals(count,((Number)totals.get("verified")).intValue());
    assertEquals(count,((Number)totals.get("total")).intValue());
    assertEquals(0,((Number)totals.get("reported")).intValue());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void undoCThenSelectDRecreditsCAndDExactlyOnce() throws Exception {
    var f=linkedPass();
    library.move(f.reader(),new Library.Step(f.entry(),0,"set","B",null),"Website");
    library.move(f.reader(),new Library.Step(f.entry(),1,"set","C",null),"Telegram");
    assertPrefix(f,"C",3);
    library.move(f.reader(),new Library.Step(f.entry(),2,"undo",null,null),"Website");
    assertPrefix(f,"B",2);
    long d=jdbc.queryForObject("select id from chapters where entry_id=? and label='D'",Long.class,f.entry());
    library.chapter(f.reader(),f.entry(),d,new Library.Chapter("D",true,4));
    assertPrefix(f,"D",4);
    var award=library.history(f.reader(),f.entry()).getFirst();
    assertEquals(2,((Number)award.get("active_gain")).intValue());
    var interval=jsonMapper.readTree(award.get("credit_labels").toString()).path("interval");
    assertEquals(2,interval.size());
    assertEquals("C",interval.get(0).path("label").asString(""));
    assertEquals("D",interval.get(1).path("label").asString(""));
    assertEquals(1,jdbc.queryForObject("select count(*) from history where entry_id=? and current_label='C' and undone",Integer.class,f.entry()));
    library.move(f.reader(),new Library.Step(f.entry(),4,"set","D",null),"Telegram");
    assertPrefix(f,"D",4);
    assertEquals(award.get("event_uid"),library.history(f.reader(),f.entry()).getFirst().get("event_uid"));
    library.move(f.reader(),new Library.Step(f.entry(),4,"undo",null,null),"Telegram");
    assertPrefix(f,"B",2);
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void shortenedAwardReleasesOnlyItsReversedSuffix() throws Exception {
    var f=linkedPass();
    library.move(f.reader(),new Library.Step(f.entry(),0,"set","C",null),"Website");
    library.move(f.reader(),new Library.Step(f.entry(),1,"correct","B",null),"Telegram");
    assertPrefix(f,"B",2);
    library.bulk(f.reader(),List.of(new Library.Step(f.entry(),2,"set","D",null)));
    assertPrefix(f,"D",4);
    assertEquals(2,((Number)library.history(f.reader(),f.entry()).getFirst().get("active_gain")).intValue());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void verifiedReorderCannotReissueAnEarlierReportOrChangeItsProvenance() throws Exception {
    var f=linkedPass();
    long id=f.entry(),reader=f.reader();
    jdbc.update("update entries set feed_override='off' where id=?",id);
    jdbc.update("delete from chapters where entry_id=?",id);
    library.move(reader,new Library.Step(id,0,"report","B",2),"Telegram");
    String archive="select event_uid,credit_labels,credit_to,report_day,report_zone from history where entry_id=? and activity_basis='reported'";
    var report=jdbc.queryForMap(archive,id);
    jdbc.update("update entries set feed_override=? where id=?",f.key(),id);
    library.move(reader,new Library.Step(id,1,"set","C",null),"Website");
    var units=f.units();
    // A and B move past C, with a new label for B but the same stable ID.
    var renamed=Map.of("label","Bonus","readerUrl",units.get(1).get("readerUrl"));
    jdbc.update("update release_feeds set releases=? where feed_key=?",jsonMapper.writeValueAsString(
        List.of(units.get(3),renamed,units.get(0),units.get(2))),f.key());
    library.move(reader,new Library.Step(id,2,"set","D",null),"Telegram");
    var totals=(Map<?,?>)reading.lifetime(reader).get("activity");
    assertEquals(4,((Number)totals.get("total")).intValue());
    assertEquals(2,((Number)totals.get("reported")).intValue());
    assertEquals(2,((Number)totals.get("verified")).intValue());
    assertEquals(report,jdbc.queryForMap(archive,id));
    library.move(reader,new Library.Step(id,3,"undo",null,null),"Website");
    library.move(reader,new Library.Step(id,4,"set","D",null),"Website");
    assertEquals(1,((Number)library.history(reader,id).getFirst().get("active_gain")).intValue());
    assertEquals(report,jdbc.queryForMap(archive,id));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void reorderedStillActiveChapterCannotEarnAgain() throws Exception {
    var f=linkedPass();
    library.move(f.reader(),new Library.Step(f.entry(),0,"set","C",null),"Website");
    assertPrefix(f,"C",3);
    var units=f.units();
    // The source now lists C, A, B, D. A and B are still active in this pass.
    jdbc.update("update release_feeds set releases=? where feed_key=?",jsonMapper.writeValueAsString(
        List.of(units.get(3),units.get(1),units.get(0),units.get(2))),f.key());
    library.move(f.reader(),new Library.Step(f.entry(),1,"set","D",null),"Telegram");
    assertPrefix(f,"D",4);
    assertEquals(1,((Number)library.history(f.reader(),f.entry()).getFirst().get("active_gain")).intValue());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void reorderedSourceCannotDuplicateOrRepriceVerifiedIdentities() throws Exception {
    long owner=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    long id=library.create(owner,new Library.Add("Archive order","",null),"Import");
    String key="dex:"+UUID.randomUUID();
    var items=new ArrayList<Map<String,String>>();
    for(String label:List.of("C","B","A","D"))
      items.add(Map.of("label",label,"readerUrl","https://mangadex.org/chapter/"+UUID.randomUUID()));
    jdbc.update("insert into release_feeds(feed_key,checked,releases,ordered_parts) values(?,now(),?,true)",key,
        jsonMapper.writeValueAsString(items.subList(0,3)));
    jdbc.update("update entries set feed_override=? where id=?",key,id);
    library.move(owner,new Library.Step(id,0,"set","C",null));
    assertEquals(3,((Number)library.history(owner,id).getFirst().get("active_gain")).intValue());
    jdbc.update("update release_feeds set releases=? where feed_key=?",
        jsonMapper.writeValueAsString(List.of(items.get(2),items.get(1),items.get(0))),key);
    library.move(owner,new Library.Step(id,1,"correct","B",null));
    assertEquals(2,((Number)library.history(owner,id).get(1).get("active_gain")).intValue());
    library.move(owner,new Library.Step(id,2,"undo",null,null));
    jdbc.update("update release_feeds set releases=? where feed_key=?",
        jsonMapper.writeValueAsString(List.of(items.get(3),items.get(1),items.get(2),items.get(0))),key);
    library.move(owner,new Library.Step(id,3,"set","D",null));
    assertEquals(1,((Number)library.history(owner,id).getFirst().get("active_gain")).intValue());
    assertEquals(4,jdbc.queryForObject("select sum(active_gain) from history where entry_id=? and not undone",Integer.class,id));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void reportedSuffixCanBeSmallerThanTheChangeInPosition() {
    long owner=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    long id=library.create(owner,new Library.Add("Small report","100",null),"Import");
    library.move(owner,new Library.Step(id,0,"report","158",8),"Website");
    assertEquals(8,((Number)library.history(owner,id).getFirst().get("active_gain")).intValue());
    library.move(owner,new Library.Step(id,1,"correct","155",null),"Telegram");
    assertEquals(5,((Number)library.history(owner,id).get(1).get("active_gain")).intValue());
    assertThrows(IllegalArgumentException.class,()->library.move(owner,new Library.Step(id,2,"report","156",2),"Website"));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void positionAndReaderReportHaveDistinctProvenance() {
    jdbc.update("insert into accounts(username,password_hash,role) values('report-test','fixture','USER')");
    long user=jdbc.queryForObject("select id from accounts where username='report-test'",Long.class);
    java.util.function.IntSupplier total=()->((Number)((Map<?,?>)reading.lifetime(user).get("activity")).get("total")).intValue();
    long base=library.create(user,new Library.Add("Position","158",null),"Import");
    assertEquals("158",library.one(user,base).get("chapter"));
    assertEquals("position",library.history(user,base).getFirst().get("activity_basis"));
    assertEquals(0,total.getAsInt());
    long read=library.create(user,new Library.Add("Read today","158",null,"novel",true),"Website");
    assertEquals(158,total.getAsInt());
    var h=library.history(user,read).getFirst();
    assertEquals("reported",h.get("activity_basis"));
    assertNotNull(h.get("report_day"));
    assertNotNull(h.get("report_zone"));
    assertEquals(0,jdbc.queryForObject("select count(*) from chapters where entry_id=?",Integer.class,read));
    long id=library.create(user,new Library.Add("Continued","100",null),"Import");
    library.move(user,new Library.Step(id,0,"set","158",null),"Telegram");
    assertEquals(158+58,total.getAsInt());
    library.move(user,new Library.Step(id,1,"set","158",null),"Website");
    assertEquals(158+58,total.getAsInt());
    library.move(user,new Library.Step(id,1,"correct","110",null),"Website");
    assertEquals(158+10,total.getAsInt());
    library.move(user,new Library.Step(id,2,"undo","",null),"Telegram");
    assertEquals(158+58,total.getAsInt());
    assertTrue(library.history(user,id).stream().anyMatch(event->"reported".equals(event.get("activity_basis"))
        && "Telegram".equals(event.get("origin"))));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void boundaryAndSuffixAcrossBulkAndTelegramUndo() {
    jdbc.update("insert into accounts(username,password_hash,role) values('sequence-reader','fixture','USER')");
    long user=jdbc.queryForObject("select id from accounts where username='sequence-reader'",Long.class);
    long id=library.add(user,new Library.Add("Sequence","",null));
    for(int i=19;i<=105;i++)
      jdbc.update("insert into chapters(entry_id,label,sort_no,is_read) values(?,?,?,false)",id,""+i,i);
    library.move(user,new Library.Step(id,0,"boundary","20",null),"Website");
    var step=new Library.Step(id,1,"set","105",null);
    library.bulk(user,List.of(step));
    java.util.function.IntSupplier checked=()->jdbc.queryForObject("select count(*) from chapters where entry_id=? and is_read",Integer.class,id);
    java.util.function.IntSupplier total=()->((Number)((Map<?,?>)reading.lifetime(user).get("activity")).get("total")).intValue();
    assertEquals(86,checked.getAsInt());
    assertEquals(86,total.getAsInt());
    assertFalse(jdbc.queryForObject("select is_read from chapters where entry_id=? and label='19'",Boolean.class,id));
    long key=jdbc.queryForObject("select id from chapters where entry_id=? and label='40'",Long.class,id);
    library.chapter(user,id,key,new Library.Chapter("40",false,40));
    assertEquals(20,checked.getAsInt());
    assertEquals(20,total.getAsInt());
    assertEquals("39",library.one(user,id).get("chapter"));
    library.move(user,new Library.Step(id,3,"undo","",null),"Telegram");
    assertEquals(86,checked.getAsInt());
    assertEquals(86,total.getAsInt());
    library.setHistoryView(user,new Library.HistoryChoice("hide"),false);
    assertEquals(List.of("first","status"),library.visibleHistory(user,id).stream().map(h->h.get("source")).toList());
    library.setHistoryView(user,new Library.HistoryChoice("show"),false);
    assertEquals(List.of("undo","correction","first","status"),library.visibleHistory(user,id).stream().map(h->h.get("source")).toList());
    assertEquals(86,total.getAsInt());
    assertThrows(IllegalStateException.class,()->library.bulk(user,List.of(step)));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void formatsAndExplicitFirstReadingSurviveIndependentChanges() {
    jdbc.update("insert into accounts(username,password_hash,role) values('format-check','fixture','USER')");
    long user=jdbc.queryForObject("select id from accounts where username='format-check'",Long.class);
    for(String format:List.of("manga","manhwa","manhua","novel","oel","other")){
      var request=new Library.Add("Fixture "+format,"158",null,format,false);
      long key=library.create(user,request,"Website");
      assertEquals(format,library.one(user,key).get("edition"));
      assertEquals("initial",library.history(user,key).getFirst().get("source"));
      assertThrows(IllegalArgumentException.class,()->library.create(user,request,"Website"));
    }
    assertEquals(6,library.list(user,Map.of()).total());
    assertThrows(IllegalArgumentException.class,()->library.create(user,
        new Library.Add("Invalid","",null,"unlisted",false),"Website"));
    long id=library.create(user,new Library.Add("Reading now","12.5",null,"novel",true),"Website");
    var history=library.history(user,id);
    assertEquals("first",history.getFirst().get("source"));
    assertEquals("",history.getFirst().get("previous"));
    assertEquals(12.5,((Number)((Map<?,?>)reading.lifetime(user).get("activity")).get("total")).doubleValue());
    library.move(user,new Library.Step(id,1,"undo","",null),"Telegram");
    assertFalse(Library.started(library.one(user,id)));
    assertEquals(0,((Number)((Map<?,?>)reading.lifetime(user).get("activity")).get("total")).intValue());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void unreadGuardsApplyAcrossChannelsAndKeepRealZero() {
    jdbc.update("insert into accounts(username,password_hash,role) values('unread-check','fixture','USER')");
    long user=jdbc.queryForObject("select id from accounts where username='unread-check'",Long.class);
    long id=library.add(user,new Library.Add("Unstarted fixture","",null));
    assertEquals(1,library.list(user,Map.of("unread","true")).total());
    for(String status:List.of("On Hold","Dropped","Rereading")){
      assertThrows(IllegalArgumentException.class,()->library.quick(user,id,new Library.Quick(0,status,null,null,true),"Telegram"));
      assertThrows(IllegalArgumentException.class,()->library.edit(user,id,
          new Library.Edit(0L,status,null,false,"","",null,"Unstarted fixture"),true,false));
    }
    assertThrows(IllegalArgumentException.class,()->reading.apply(user,id,
        new Reading.Command(0,"start",null,"0","12",true,true,UUID.randomUUID().toString()),"Website"));
    assertTrue(library.history(user,id).isEmpty());
    assertTrue(reading.passes(user,id).isEmpty());
    assertEquals(0,((Number)library.one(user,id).get("revision")).longValue());
    library.chapter(user,id,null,new Library.Chapter("Prologue",true,1));
    assertTrue(Library.started(library.one(user,id)));
    assertEquals(0,library.list(user,Map.of("unread","true")).total());
    for(String label:List.of("0","0.5","1","100")){
      long key=library.add(user,new Library.Add("Saved "+label,label,null));
      library.quick(user,key,new Library.Quick(0,"On Hold",null,null,false),"Website");
      assertThrows(IllegalArgumentException.class,()->library.quick(user,key,
          new Library.Quick(1,"Plan to Read",null,null,false),"Website"));
      assertEquals(1,library.history(user,key).size());
    }
    for(String label:List.of("0","0.5","Prologue","1")){
      long key=library.add(user,new Library.Add("Planned "+label,"",null));
      library.quick(user,key,new Library.Quick(0,"Plan to Read",null,null,false),"Telegram");
      library.move(user,new Library.Step(key,1,"set",label,null),"Website");
      assertEquals("Reading",library.one(user,key).get("status"));
      assertEquals("Plan to Read",library.history(user,key).get(1).get("previous"));
      library.move(user,new Library.Step(key,2,"undo","",null),"Telegram");
      assertEquals("Plan to Read",library.one(user,key).get("status"));
      assertEquals("",library.one(user,key).get("chapter"));
      assertFalse(Library.started(library.one(user,key)));
      library.remove(user,key,3);
    }
    assertEquals(0,library.list(user,Map.of("unread","true")).total());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void readingControlsAreSharedAndNeverRewriteChapters() {
    jdbc.update("insert into accounts(username,password_hash,role) values('status-reader','fixture','USER')");
    long user=jdbc.queryForObject("select id from accounts where username='status-reader'",Long.class);
    telegram.handle(1,8801,889,"/start "+telegram.issue(user));
    long id=library.add(user,new Library.Add("Winter Beacon","012.5a",null));
    var managed=Map.of("manageable","true","size","1");
    jdbc.update("update entries set feed_override='mu:beacon' where id=?",id);
    jdbc.update("insert into release_feeds(feed_key,latest,listed_label,ordered_parts) values('mu:beacon','13','13',true)");
    news.collect();
    library.quick(user,id,new Library.Quick(0,null,null,true,false),"Website");
    assertEquals(1,library.localBookmarks(user).size());
    library.quick(user,id,new Library.Quick(0,"Completed",null,null,false),"Website");
    assertEquals(0,library.list(user,managed).total());
    assertTrue(telegram.handle(1,8802,889,"/status Winter Beacon").toString().contains("On Hold"));
    telegram.handle(1,8803,889,"/status #"+id+" 1 4");
    assertEquals(1,library.list(user,managed).total());
    assertEquals("On Hold",library.history(user,id).getFirst().get("current_label"));
    jdbc.update("update release_feeds set listed_label='14' where feed_key='mu:beacon'");
    news.collect();
    assertTrue(telegram.handle(1,8804,889,"/status #"+id+" 2 5").toString().contains("Drop title"));
    assertEquals("On Hold",library.one(user,id).get("status"));
    String token=jdbc.queryForObject("select pending_code from telegram_links where chat_id=889",String.class);
    telegram.handle(1,8805,889,"/status confirm "+token);
    assertEquals(0,library.list(user,managed).total());
    assertEquals(1,library.list(user,Map.of()).total());
    assertEquals("On Hold",library.history(user,id).getFirst().get("previous"));
    assertEquals("Dropped",library.history(user,id).getFirst().get("current_label"));
    assertTrue(telegram.handle(1,8806,889,"/read #"+id+" 25").toString().contains("Dropped"));
    jdbc.update("update release_feeds set listed_label='15' where feed_key='mu:beacon'");
    news.collect();
    assertEquals(List.of("14"),jdbc.queryForList("select label from lily_inbox where entry_id=? and dismissed",String.class,id));
    library.quick(user,id,new Library.Quick(3,"Reading",null,null,false),"Website");
    assertEquals("012.5a",library.one(user,id).get("chapter"));
    assertEquals("Reading",library.history(user,id).getFirst().get("current_label"));
    assertEquals("Dropped",library.history(user,id).getFirst().get("previous"));
    jdbc.update("update release_feeds set listed_label='16' where feed_key='mu:beacon'");
    news.collect();
    assertEquals(List.of("16"),jdbc.queryForList("select label from lily_inbox where entry_id=? and not dismissed",String.class,id));
    jdbc.update("update entries set status_since=null,last_read=timestampadd(month,-4,now()) where id=?",id);
    library.holdInactive();
    library.holdInactive();
    assertEquals("On Hold",library.one(user,id).get("status"));
    library.move(user,new Library.Step(id,5,"set","17",null));
    assertEquals("Reading",library.one(user,id).get("status"));
    assertEquals("17",library.one(user,id).get("chapter"));
    assertEquals(7,library.history(user,id).size());
    assertEquals("On Hold",library.history(user,id).get(1).get("previous"));
    library.move(user,new Library.Step(id,6,"undo","",null),"Telegram");
    assertEquals("On Hold",library.one(user,id).get("status"));
    assertEquals("012.5a",library.one(user,id).get("chapter"));
    var reversed=library.history(user,id);
    assertEquals(reversed.get(2).get("event_uid"),reversed.get(0).get("reverses"));
    assertEquals(reversed.get(3).get("event_uid"),reversed.get(1).get("reverses"));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void droppedWritesAndStaleActionsAreRejected(){
    long user=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    long id=library.add(user,new Library.Add("Quiet Gate","0",null));
    assertThrows(IllegalArgumentException.class,()->library.quick(user,id,new Library.Quick(0,"Dropped",null,null,false),"Website"));
    library.quick(user,id,new Library.Quick(0,"Dropped",null,null,true),"Website");
    assertThrows(IllegalStateException.class,()->library.quick(user,id,new Library.Quick(0,"Reading",null,null,false),"Website"));
    for(String action:List.of("set","add","reset","undo"))
      assertThrows(IllegalArgumentException.class,()->library.bulk(user,List.of(new Library.Step(id,1,action,"1",1))));
    assertThrows(IllegalArgumentException.class,()->library.chapter(user,id,null,new Library.Chapter("1",true,1)));
    assertEquals("0",library.one(user,id).get("chapter"));
    assertEquals(1,library.history(user,id).size());
  }
  @Test
  @org.springframework.transaction.annotation.Transactional
  void twoReaderRepliesArePrivateAndReachTheRightConversation()throws Exception{
    for(String user:List.of("garden-reader","secret-login")){
      jdbc.update("insert into accounts(username,password_hash,role) select ?,password_hash,'READER' from accounts where username='admin'",user);
    }
    var first=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("garden-reader");
    var second=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("secret-login");
    long one=jdbc.queryForObject("select id from accounts where username='garden-reader'",Long.class);
    long two=jdbc.queryForObject("select id from accounts where username='secret-login'",Long.class);
    long a=library.add(one,new Library.Add("Silent Garden","12",null));
    long b=library.add(two,new Library.Add("Silent Garden","",null));
    jdbc.update("update entries set edition=null where id in (?,?)",a,b);
    telegram.handle(9,4001,884,"/start "+telegram.issue(one));
    jdbc.update("update accounts set verified_email='reader@example.org',mail_topics=64,chat_topics=64,email_general=false,email_chapters='off' where id=?",one);
    String url="/api/comments/0?entry=";
    long root=comment(url+a,first,null);
    comment(url+a,first,root);
    assertEquals(0,jdbc.queryForObject("select count(*) from notifications where owner=? and topic=64",Integer.class,one));
    // A chapter mute must not suppress a reply to this title.
    jdbc.update("update entries set alerts_excluded=true where id=?",a);
    long reply=comment(url+b,second,root);
    String inbox=mvc.perform(get("/api/notices").with(first)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertTrue(inbox.contains("Reader "+two+" replied to your comment on Silent Garden"));
    assertFalse(inbox.contains("secret-login"));
    assertEquals(a,jdbc.queryForObject("select target from notifications where reply_id=?",Long.class,reply));
    com.mangavault.telegram.DeliveryProbe.check(jdbc,one,884,"/updates?reply="+reply+"&series=0&entry="+a,true);
    jdbc.update("update entries set status='Dropped' where id=?",a);
    comment(url+b,second,root);
    assertEquals(1,jdbc.queryForObject("select count(*) from notifications where owner=? and topic=64",Integer.class,one));
    jdbc.update("insert into catalogue(id,title,format) values(930046,'Glass Garden','manga')");
    String series="/api/comments/930046";
    long thread=comment(series,first,null);
    long next=comment(series,second,thread);
    var third=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin");
    long nested=comment(series,third,next);
    assertEquals(List.of(two),jdbc.queryForList("select owner from notifications where reply_id=?",Long.class,nested));
    assertEquals(thread,jdbc.queryForObject("select parent from comments where id=?",Long.class,nested));
    assertEquals(next,jdbc.queryForObject("select reply_to from comments where id=?",Long.class,nested));
    long own=comment(series,third,nested);
    assertEquals(0,jdbc.queryForObject("select count(*) from notifications where reply_id=?",Integer.class,own));
    // Seed older activity outside the anti-spam window. Ordering uses root IDs.
    for(int i=0;i<21;i++)jdbc.update("insert into comments(topic,author,body,spoiler,created) values('series:930046',?,'later',false,timestampadd(minute,-10,now()))",two);
    mvc.perform(get(series+"?focus="+nested).with(first)).andExpect(status().isOk()).andExpect(jsonPath("$.page").value(1));
    com.mangavault.telegram.DeliveryProbe.check(jdbc,one,884,"/updates?reply="+next+"&series=930046",true);
    jdbc.update("update accounts set mail_topics=0,chat_topics=0 where id=?",one);
    comment(series,second,thread);
    com.mangavault.telegram.DeliveryProbe.check(jdbc,one,884,"",false);
    com.mangavault.telegram.DeliveryProbe.bulk(jdbc,one);
  }

  long comment(String url,org.springframework.test.web.servlet.request.RequestPostProcessor reader,Long parent)throws Exception{
    return Long.parseLong(mvc.perform(post(url).with(reader)
        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
        .contentType("application/json").content("{\"body\":\"A note\",\"spoiler\":false,\"parent\":"+parent+"}"))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void sharedListsAndFilteredPagination()throws Exception{
    jdbc.update("insert into accounts(username,password_hash,role) values('list-reader','fixture','READER')");
    long user=jdbc.queryForObject("select id from accounts where username='list-reader'",Long.class);
    var reader=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("list-reader");
    telegram.handle(9,2001,855,"/start "+telegram.issue(user));
    for(int i=0;i<10;i++)library.add(user,new Library.Add("Garden "+i,"",null));
    long entry=library.add(user,new Library.Add("Orchard","3",null));
    jdbc.update("update entries set status='Reading',favorite=true,feed_override='mu:orchard' where id=?",entry);
    jdbc.update("insert into release_feeds(feed_key,latest,listed_label,ordered_parts) values('mu:orchard','3','3',true)");
    news.collect();
    jdbc.update("update release_feeds set listed_label='4' where feed_key='mu:orchard'");
    news.collect();
    var cursor=java.util.regex.Pattern.compile("/status page:1:[0-9a-f]{32}").matcher(telegram.handle(9,2002,855,"/status Garden").toString());
    assertTrue(cursor.find());
    var next=telegram.handle(9,2003,855,cursor.group()).toString();
    assertTrue(next.contains("Previous")&&!next.contains("Orchard"));
    for(int bit:List.of(16,32,64,1,4))telegram.handle(9,2100+bit,855,"/alert "+bit);
    assertEquals(117,jdbc.queryForObject("select alerts from lily_preferences where owner=?",Integer.class,user));
    mvc.perform(get("/api/inbox").with(reader)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    mvc.perform(post("/api/telegram/manage").with(reader)
        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
        .contentType("application/json").content("{\"action\":\"exclude\",\"entry\":"+entry+"}")).andExpect(status().isOk());
    assertTrue(telegram.handle(9,2220,855,"/alert details 0").toString().contains("Orchard"));
    jdbc.update("update accounts set email_chapters='favorites' where id=?",user);
    telegram.handle(9,2221,855,"/alert 8");
    assertEquals(8,jdbc.queryForObject("select alerts from lily_preferences where owner=?",Integer.class,user));
    assertFalse(telegram.handle(9,2222,855,"/latest").toString().contains("Orchard"));
    mvc.perform(get("/api/inbox").with(reader)).andExpect(jsonPath("$.length()").value(0));
    telegram.handle(9,2223,855,"/alert 8");
    assertEquals(117,jdbc.queryForObject("select alerts from lily_preferences where owner=?",Integer.class,user));
    telegram.handle(9,2224,855,"/alert 8@0");
    assertEquals(117,jdbc.queryForObject("select alerts from lily_preferences where owner=?",Integer.class,user));
    assertEquals("favorites",jdbc.queryForObject("select email_chapters from accounts where id=?",String.class,user));
    telegram.handle(9,2225,855,"/alert off");
    jdbc.update("update accounts set email_chapters='off' where id=?",user);
    jdbc.update("update entries set alerts_excluded=false where id=?",entry);
    jdbc.update("update release_feeds set listed_label='5' where feed_key='mu:orchard'");
    news.collect();
    telegram.handle(9,2226,855,"/alert 16");
    mvc.perform(get("/api/inbox").with(reader)).andExpect(jsonPath("$.length()").value(0));
    jdbc.update("update release_feeds set listed_label='6' where feed_key='mu:orchard'");
    news.collect();
    news.collect();
    mvc.perform(get("/api/inbox").with(reader)).andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].label").value("6"));
  }

  @Test @org.springframework.transaction.annotation.Transactional
  void clearScopeIncludesUnloadedRowsAndRetainsNewArrivals() throws Exception {
    jdbc.update("insert into accounts(username,password_hash,role) select 'scope-test',password_hash,'READER' from accounts where username='admin'");
    long user=jdbc.queryForObject("select id from accounts where username='scope-test'",Long.class);
    var reader=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("scope-test");
    for(int i=0;i<65;i++)jdbc.update("insert into notifications(owner,message) values(?,'Old notice')",user);
    long bound=jdbc.queryForObject("select max(id) from notifications where owner=?",Long.class,user);
    jdbc.update("insert into notifications(owner,message) values(?,'Fresh notice')",user);
    jdbc.update("insert into notifications(owner,message) select id,'Other account' from accounts where username='admin'");
    long first=library.add(user,new Library.Add("A Garden","2",null));
    long second=library.add(user,new Library.Add("Another Garden","3",null));
    for(long entry:List.of(first,second)){
      jdbc.update("update entries set feed_override='mu:sample',favorite=? where id=?",entry==first,entry);
      jdbc.update("insert into lily_inbox(owner,entry_id,feed,label) values(?,?,'mu:sample','4')",user,entry);
    }
    long chapter=jdbc.queryForObject("select max(id) from lily_inbox where owner=?",Long.class,user);
    for(String action:List.of("clear-general","clear-general","clear-favorites")){
      mvc.perform(post("/api/notices").param("action",action).param("item",String.valueOf(action.equals("clear-favorites")?chapter:bound))
          .with(reader).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
          .andExpect(status().is2xxSuccessful());
    }
    assertEquals("Fresh notice",jdbc.queryForObject("select message from notifications where owner=?",String.class,user));
    assertEquals(1,jdbc.queryForObject("select count(*) from notifications where message='Other account'",Integer.class));
    assertEquals(second,jdbc.queryForObject("select entry_id from lily_inbox where owner=? and not dismissed",Long.class,user));
  }

  @Test @org.springframework.transaction.annotation.Transactional
  void progressReversalsAndOriginalNameStaysPrivate() throws Exception {
    jdbc.update("insert into accounts(username,password_hash,role) select 'counter-reader',password_hash,'READER' from accounts where username='admin'");
    long user=jdbc.queryForObject("select id from accounts where username='counter-reader'",Long.class);
    var reader=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("counter-reader");
    String original="The Beginning After The End";
    long entry=library.add(user,new Library.Add(original,"0",null));
    for(String label:List.of("50","20","21","50","51")){
      long revision=((Number)library.one(user,entry).get("revision")).longValue();
      library.move(user,new Library.Step(entry,revision,"set",label,null),label.equals("21")?"Telegram":"Website");
    }
    mvc.perform(get("/api/insights").with(reader)).andExpect(jsonPath("$.gain").value(51)).andExpect(jsonPath("$.updates").value(4));
    mvc.perform(get("/api/calendar").with(reader)).andExpect(jsonPath("$[0].current").value(51));
    long revision=((Number)library.one(user,entry).get("revision")).longValue();
    var undo=new Library.Step(entry,revision,"undo",null,null);
    library.move(user,undo);
    mvc.perform(get("/api/insights").with(reader)).andExpect(jsonPath("$.gain").value(50));
    revision=((Number)library.one(user,entry).get("revision")).longValue();
    library.edit(user,entry,new Library.Edit(revision,"Reading",null,false,"","",null,"Private shelf name"),false,false);
    assertEquals(1,library.list(user,Map.of("q",original)).total());
    assertEquals("50",library.one(user,entry).get("chapter"));
    assertThrows(IllegalStateException.class,()->library.move(user,undo));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void moriartyBoundariesAndUndo() throws Exception {
    var csrf=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf();
    var json=org.springframework.http.MediaType.APPLICATION_JSON;
    long id=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    jdbc.update("insert into accounts(username,password_hash,role) values('other-moriarty','fixture','READER')");
    long other=jdbc.queryForObject("select id from accounts where username='other-moriarty'",Long.class);
    long first=library.add(id,new Library.Add("Silver Garden","",null));
    long second=library.add(id,new Library.Add("Green Garden","",null));
    long foreign=library.add(other,new Library.Add("Hidden Garden","",null));
    jdbc.update("insert into collection_names(owner,name) values(?,'Garden')",id);
    var login=mvc.perform(post("/api/login").with(csrf).param("username","admin").param("password","integration-test-only"))
        .andExpect(status().isNoContent()).andReturn();
    var session=(org.springframework.mock.web.MockHttpSession)login.getRequest().getSession(false);
    mvc.perform(get("/api/moriarty").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.global").value(false))
        .andExpect(jsonPath("$.enabled").value(true)).andExpect(jsonPath("$.external").value(false));
    var reader=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("other-moriarty").roles("READER");
    mvc.perform(get("/api/admin/moriarty").with(reader)).andExpect(status().isForbidden());
    mvc.perform(put("/api/admin/moriarty").with(reader).with(csrf).contentType(json).content("{}"))
        .andExpect(status().isForbidden());
    mvc.perform(put("/api/moriarty").with(reader).with(csrf).contentType(json)
        .content("{\"enabled\":false,\"personal\":false,\"external\":true}")).andExpect(status().isOk());
    mvc.perform(get("/api/moriarty").session(session)).andExpect(jsonPath("$.enabled").value(true));
    String query="{\"text\":\"my unread\"}";
    mvc.perform(post("/api/moriarty/ask").session(session).with(csrf).contentType(json).content(query)).andExpect(status().isBadRequest());
    jdbc.update("update moriarty_control set enabled=1");
    String registry="/api/admin/moriarty/registry";
    mvc.perform(get(registry).with(reader)).andExpect(status().isForbidden());
    mvc.perform(get(registry).session(session)).andExpect(status().isOk())
        .andExpect(jsonPath("$.routes.length()").value(11)).andExpect(jsonPath("$.options.minutes").value(120));
    String route="""
        {"provider":"groq","model":"openai/gpt-oss-20b","specialty":"Fast","priority":30,"ceiling":200,"revision":0,"freeAccount":true,"approved":true,"enabled":true,"retired":false}
        """;
    mvc.perform(put(registry).with(reader).with(csrf).contentType(json).content(route)).andExpect(status().isForbidden());
    mvc.perform(put(registry).session(session).with(csrf).contentType(json).content(route)).andExpect(status().isBadRequest());
    jdbc.update("insert into route_checks values('groq','openai/gpt-oss-20b','Text','Passed',now())");
    String reportPath="/api/admin/lily/reports";
    mvc.perform(get(reportPath).with(reader)).andExpect(status().isForbidden());
    String schedule="{\"enabled\":true,\"hour\":0,\"revision\":0,\"confirmed\":true}";
    mvc.perform(post(reportPath).with(reader).with(csrf).contentType(json).content(schedule)).andExpect(status().isForbidden());
    mvc.perform(post(reportPath).session(session).with(csrf).contentType(json).content(schedule)).andExpect(status().isOk());
    var stamp=java.time.Instant.now();
    reports.collectAt(stamp);
    reports.collectAt(stamp);
    mvc.perform(get(reportPath).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.days.length()").value(1));
    String capabilities="/api/admin/lily/features";
    mvc.perform(get(capabilities).with(reader)).andExpect(status().isForbidden());
    var enable="""
        {"capability":"Documents","revision":0,"action":"Enable","confirmed":true}
        """;
    mvc.perform(post(capabilities).with(reader).with(csrf).contentType(json).content(enable)).andExpect(status().isForbidden());
    mvc.perform(post(capabilities).session(session).with(csrf).contentType(json).content(enable)).andExpect(status().isConflict());
    mvc.perform(post(capabilities).session(session).with(csrf).contentType(json).content(enable.replace("Enable","Test"))).andExpect(status().isOk());
    mvc.perform(post(capabilities).session(session).with(csrf).contentType(json).content(enable.replace(":0",":1"))).andExpect(status().isOk());
    assertEquals("Documents",jdbc.queryForObject("select capability from lily_features where enabled",String.class));
    mvc.perform(put(registry).session(session).with(csrf).contentType(json).content(route)).andExpect(status().isOk());
    mvc.perform(put(registry).session(session).with(csrf).contentType(json).content(route)).andExpect(status().isConflict());
    mvc.perform(get("/api/moriarty").session(session)).andExpect(jsonPath("$.external").value(true));
    jdbc.update("update model_routes set enabled=false");
    String page="/api/background/login/mobile";
    var image=new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(200,160,1),"jpg",image);
    var picture="{\"content\":\""+java.util.Base64.getEncoder().encodeToString(image.toByteArray())+"\",\"x\":60,\"y\":30,\"shade\":50}";
    for(var surface:java.util.List.of("login","dashboard")){
      String path="/api/admin/background/"+surface+"/mobile";
      mvc.perform(put(path).with(reader).with(csrf).contentType(json).content(picture)).andExpect(status().isForbidden());
      mvc.perform(put(path).session(session).with(csrf).contentType(json).content(picture)).andExpect(status().isOk());
    }
    mvc.perform(get(page)).andExpect(status().isOk()).andExpect(jsonPath("$.x").value(60));
    mvc.perform(get("/api/background/dashboard/mobile")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/background/login/mobile-old")).andExpect(status().isUnauthorized());
    mvc.perform(put("/api/admin/background/login/mobile").session(session).with(csrf).contentType(json).content("{\"content\":\"YWJj\",\"x\":50,\"y\":50,\"shade\":20}")).andExpect(status().isBadRequest());
    mvc.perform(put("/api/admin/background/login/mobile").session(session).with(csrf).contentType(json).content("{\"x\":50,\"y\":50,\"shade\":20}")).andExpect(status().isOk());
    mvc.perform(get(page)).andExpect(jsonPath("$.x").value(50));
    mvc.perform(get("/api/admin/background/login/mobile").session(session)).andExpect(jsonPath("$.x").value(60));
    mvc.perform(get("/api/background/dashboard/mobile").with(reader)).andExpect(jsonPath("$.x").value(60));
    mvc.perform(get("/api/moriarty").with(reader)).andExpect(jsonPath("$.global").value(true))
        .andExpect(jsonPath("$.enabled").value(false)).andExpect(jsonPath("$.external").value(false));
    mvc.perform(post("/api/moriarty/ask").with(reader).with(csrf).contentType(json).content(query)).andExpect(status().isBadRequest());
    jdbc.update("insert into catalogue(id,title,edition_uid,aliases,format) values(989112,'Quiet  River',uuid(),'Silent River','manga')");
    String uid=jdbc.queryForObject("select edition_uid from catalogue where id=989112",String.class);
    jdbc.update("insert into moriarty_usage values(utc_date(),'fixture',?,'SEARCH',2)",other);
    mvc.perform(post("/api/admin/moriarty/reset/"+other).session(session).with(csrf)).andExpect(status().isOk());
    assertEquals(2,jdbc.queryForObject("select reset_at_count from moriarty_reader where owner=?",Integer.class,other));
    assertEquals(2,jdbc.queryForObject("select attempts from moriarty_usage where actor=?",Integer.class,other));
    jdbc.update("insert into model_calls(actor,provider,model,task,channel,outcome) values(?,'fixture','test','SEARCH','Website','Timed out')",other);
    jdbc.update("update moriarty_usage set attempts=3 where actor=?",other);
    mvc.perform(get("/api/admin/moriarty").session(session)).andExpect(status().isOk())
        .andExpect(jsonPath("$.readers[?(@.id=="+other+")].credited").value(org.hamcrest.Matchers.contains(3)));
    jdbc.update("insert into model_calls(actor,provider,model,task,channel,outcome,opened) values(?,'fixture','older','SEARCH','Telegram','Success',date_sub(utc_date(),interval 1 day))",other);
    mvc.perform(get(registry).session(session)).andExpect(status().isOk())
        .andExpect(jsonPath("$.metrics[?(@.model=='older')].days_ago").value(org.hamcrest.Matchers.contains(1)));
    String activity="{\"text\":\"How many chapters did I read this month?\"}";
    mvc.perform(post("/api/moriarty/ask").session(session).with(csrf).contentType(json).content(activity))
        .andExpect(status().isOk()).andExpect(jsonPath("$.route").value("/history"))
        .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Last month in full")));
    mvc.perform(post("/api/moriarty/ask").with(reader).with(csrf).contentType(json).content(activity))
        .andExpect(status().isBadRequest());
    mvc.perform(post("/api/moriarty/ask").session(session).with(csrf).contentType(json)
        .content("{\"text\":\"Tell me about it\",\"subject\":99999991}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("no longer available")));
    mvc.perform(post("/api/moriarty/highlights").session(session).with(csrf).contentType(json).content("[989112]"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
    for(var text:java.util.List.of("unread chapters","find manga","compare Quiet River vs Quiet River","for you","case files"))
      mvc.perform(post("/api/moriarty/ask").session(session).with(csrf).contentType(json).content("{\"text\":\""+text+"\"}")).andExpect(status().isOk());
    mvc.perform(post("/api/admin/sources").session(session).with(csrf).contentType(json)
        .content("{\"action\":\"suggest\",\"data\":\"Silent River\",\"revision\":0,\"version\":0,\"reviewed\":false}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.editions[0].edition_uid").value(uid));
    String probe="{\"focus\":\"catalogue\",\"subject\":989112,\"external\":true}";
    mvc.perform(post("/api/moriarty/ask").session(session).with(csrf).contentType(json).content(probe))
        .andExpect(status().isBadRequest());
    mvc.perform(put("/api/moriarty").session(session).with(csrf).contentType(json)
        .content("{\"enabled\":true,\"personal\":true,\"external\":true}")).andExpect(status().isOk());
    mvc.perform(post("/api/moriarty/ask").session(session).with(csrf).contentType(json).content(probe))
        .andExpect(status().isOk()).andExpect(jsonPath("$.assisted").value(false));
    String cases="/api/admin/moriarty/cases";
    mvc.perform(get(cases).session(session)).andExpect(status().isOk());
    jdbc.update("insert into catalogue(id,title,edition_uid,format) values(989113,'Silent River',uuid(),'novel')");
    String proposal=mvc.perform(post(cases+"/"+uid+"/inspect").session(session).with(csrf))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertTrue(new tools.jackson.databind.ObjectMapper().readTree(proposal).path("related").toString().contains("Silent River"));
    String token=new tools.jackson.databind.ObjectMapper().readTree(proposal).at("/choices/0/token").asString();
    String approval="{\"tokens\":[\""+token+"\"]}";
    mvc.perform(post(cases).session(session).with(csrf).contentType(json).content(approval)).andExpect(status().isOk());
    assertEquals("Silent River",jdbc.queryForObject("select title from catalogue where id=989112",String.class));
    long caseId=jdbc.queryForObject("select id from moriarty_cases where edition=?",Long.class,uid);
    mvc.perform(post(cases+"/undo").session(session).with(csrf).contentType(json).content("{\"ids\":["+caseId+"]}")).andExpect(status().isOk());
    assertEquals("Quiet  River",jdbc.queryForObject("select title from catalogue where id=989112",String.class));
    jdbc.update("update catalogue set title='Changed' where id=989112");
    mvc.perform(post(cases).session(session).with(csrf).contentType(json).content(approval)).andExpect(status().isConflict());
    mvc.perform(get("/api/admin/moriarty").session(session)).andExpect(status().isOk());
    mvc.perform(post("/api/moriarty/ask").session(session).with(csrf).contentType(json).content(query))
        .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Hidden Garden"))));
    mvc.perform(post("/api/moriarty/ask").session(session).with(csrf).contentType(json).content("{\"text\":\"My library unread Garden\"}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.entries.length()").value(2))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Hidden Garden"))));
    String payload="{\"shelf\":\"Garden\",\"entries\":[{\"id\":"+first+",\"revision\":0},{\"id\":"+second+",\"revision\":0}]}";
    mvc.perform(post("/api/moriarty/collection").session(session).with(csrf).contentType(json).content(payload)).andExpect(status().isOk());
    String batch=jdbc.queryForObject("select batch from moriarty_actions where entry_id=?",String.class,first);
    long action=jdbc.queryForObject("select id from moriarty_actions where entry_id=?",Long.class,first);
    assertEquals(2,jdbc.queryForObject("select count(*) from moriarty_actions where owner=? and batch=?",Integer.class,id,batch));
    mvc.perform(get("/api/moriarty/history").session(session)).andExpect(status().isOk());
    jdbc.update("update moriarty_control set enabled=0");
    mvc.perform(post("/api/moriarty/undo").session(session).with(csrf).contentType(json).content("{\"batch\":\""+batch+"\",\"actions\":["+action+"]}")).andExpect(status().isOk());
    assertEquals("",jdbc.queryForObject("select shelves from entries where id=?",String.class,first));
    jdbc.update("update entries set revision=revision+1 where id=?",second);
    mvc.perform(post("/api/moriarty/undo").session(session).with(csrf).contentType(json).content("{\"batch\":\""+batch+"\",\"actions\":[]}")).andExpect(status().isConflict());
    assertEquals("Garden",jdbc.queryForObject("select shelves from entries where id=?",String.class,second));
    assertNull(jdbc.queryForObject("select shelves from entries where id=?",String.class,foreign));
  }
  @Test @org.springframework.transaction.annotation.Transactional
  void deliverySeparatesChannelsAndReaderPermissions() throws Exception {
    jdbc.update("insert into accounts(username,password_hash,role,email_chapters,verified_email,chat_chapters) values('delivery-fixture','sample','READER','library','synthetic@example.org',true)");
    long user=jdbc.queryForObject("select id from accounts where username='delivery-fixture'",Long.class);
    var reader=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("delivery-fixture");
    mvc.perform(get("/api/admin/reading-delivery").with(reader)).andExpect(status().isForbidden());
    mvc.perform(get("/api/account/reading-delivery").with(reader)).andExpect(status().isOk()).andExpect(jsonPath("$.list.length()").value(3));
    jdbc.update("insert into telegram_links(owner,slot,chat_id,paused) values(?,1,1938,0),(?,2,1939,1)",user,user);
    jdbc.update("insert into lily_preferences(owner,alerts,shared_lists) values(?,8,true) on duplicate key update alerts=8,shared_lists=true",user);
    long entry=library.add(user,new Library.Add("Coastal View","3",null));
    jdbc.update("update entries set status='Reading',feed_override='mu:coastal' where id=?",entry);
    jdbc.update("insert into release_feeds(feed_key,latest,listed_label,ordered_parts) values('mu:coastal','3','3',true)");
    news.collect();
    jdbc.update("update release_feeds set listed_label='4' where feed_key='mu:coastal'");
    news.collect();news.collect();
    assertEquals(List.of("Email Queued","Telegram Queued","Website Published"),jdbc.queryForList(
      "select concat(channel,' ',state) from reading_delivery where owner=? order by channel",String.class,user));
    mvc.perform(get("/api/inbox").with(reader)).andExpect(jsonPath("$[0].label").value("4"));
    jdbc.update("update entries set alerts_excluded=true where id=?",entry);
    jdbc.update("update release_feeds set listed_label='5' where feed_key='mu:coastal'");
    news.collect();
    assertEquals(3,jdbc.queryForObject("select count(*) from reading_delivery where owner=?",Integer.class,user));
    jdbc.update("update entries set alerts_excluded=false where id=?",entry);
    com.mangavault.telegram.ReadingProbe.exercise(jdbc,user,entry);
  }
  @Test
  @org.springframework.transaction.annotation.Transactional
  void datedReportsKeepEarlierDaysAndUndoAcrossChannels() {
    jdbc.update("insert into accounts(username,password_hash,role) values('dated-reader','fixture','USER')");
    long owner=jdbc.queryForObject("select id from accounts where username='dated-reader'",Long.class);
    long id=library.create(owner,new Library.Add("Dated reports","",null),"Import");
    telegram.handle(1,32000,982,"/start "+telegram.issue(owner));
    for(int i=0;i<3;i++){
      String end=List.of("First extra","Second extra","Third extra").get(i);
      library.move(owner,new Library.Step(id,i,"report",end,List.of(4,8,6).get(i)),"Website");
      jdbc.update("update history set report_day=? where entry_id=? and current_label=? and activity_basis='reported'",
          "2026-11-0"+(i+1),id,end);
    }
    String gains="select active_gain from history where entry_id=? and activity_basis='reported' order by id";
    String audit="select event_uid,report_day,report_zone,credit_to,credit_labels from history where entry_id=? and activity_basis='reported' order by id";
    var original=jdbc.queryForList(audit,id);
    var q=library.clarification(owner,id,3,null,"Middle scene");
    assertNotNull(q);
    assertEquals(3,q.reports().size());
    assertEquals("2026-11-02",q.reports().get(1).day());
    assertEquals("Second extra",q.reports().get(1).end());
    assertEquals(8,q.reports().get(1).maximum());
    assertNull(library.clarification(owner,id,3,null,"First extra"));
    String cmd="/reread #"+id+"@3 fix Middle scene";
    assertTrue(telegram.handle(1,32001,982,cmd).toString().contains("2026-11-02"));
    assertTrue(telegram.handle(1,32002,982,cmd+" / 2 / 9").toString().contains("2026-11-02"));
    assertEquals(List.of(4,8,6),jdbc.queryForList(gains,Integer.class,id));
    var preview=telegram.handle(1,32003,982,cmd+" / 2 / 5").toString();
    assertTrue(preview.contains("Lifetime · 18 → 9"));
    assertTrue(preview.contains("8 original · 8 → 5 active"));
    assertEquals(List.of(4,8,6),jdbc.queryForList(gains,Integer.class,id));
    var approval=java.util.regex.Pattern.compile("apply [a-f0-9]{8}").matcher(preview);
    assertTrue(approval.find());
    assertTrue(telegram.handle(1,32004,982,cmd+" / 2 / 5 / "+approval.group()).toString().contains("Undo"));
    assertEquals(List.of(4,5,0),jdbc.queryForList(gains,Integer.class,id));
    assertEquals(original,jdbc.queryForList(audit,id));
    assertEquals(9,((Number)((Map<?,?>)reading.lifetime(owner).get("activity")).get("total")).intValue());
    assertTrue(jdbc.queryForObject("select credit_labels from history where entry_id=? and source='correction'",
        String.class,id).contains(q.reports().get(1).id()));
    library.move(owner,new Library.Step(id,4,"undo",null,null),"Website");
    assertEquals("Third extra",library.one(owner,id).get("chapter"));
    assertEquals(List.of(4,8,6),jdbc.queryForList(gains,Integer.class,id));
    assertEquals(original,jdbc.queryForList(audit,id));
    assertEquals(18,((Number)((Map<?,?>)reading.lifetime(owner).get("activity")).get("total")).intValue());
    String lower="/reread #"+id+"@5 counts 2 / 5";
    var countPreview=telegram.handle(1,32005,982,lower).toString();
    assertTrue(countPreview.contains("Lifetime · 18 → 15"));
    assertTrue(countPreview.contains("2026-11-02 total · 8 → 5"));
    var stamp=java.util.regex.Pattern.compile("apply [a-f0-9]{8}").matcher(countPreview);
    assertTrue(stamp.find());
    assertTrue(telegram.handle(1,32006,982,lower+" / "+stamp.group()).toString().contains("Undo"));
    assertEquals(List.of(4,5,6),jdbc.queryForList(gains,Integer.class,id));
    assertEquals(original,jdbc.queryForList(audit,id));
    assertEquals("Third extra",library.one(owner,id).get("chapter"));
    var adjusted=library.countOptions(owner,id,6,null);
    assertEquals(5,adjusted.reports().get(1).maximum());
    assertEquals(8,adjusted.reports().get(1).original().intValueExact());
    assertEquals(15,adjusted.lifetime().intValueExact());
    // A position correction cuts the current balance, without reallocating the earlier edit.
    var middle=adjusted.reports().get(1).id();
    assertEquals(q.reports().get(1).id(),middle);
    library.move(owner,new Library.Step(id,6,"correct","Middle scene",3,middle),"Website");
    assertEquals(List.of(4,3,0),jdbc.queryForList(gains,Integer.class,id));
    assertEquals(7,((Number)((Map<?,?>)reading.lifetime(owner).get("activity")).get("total")).intValue());
    assertEquals(original,jdbc.queryForList(audit,id));
    library.move(owner,new Library.Step(id,7,"undo",null,null),"Telegram");
    assertEquals(List.of(4,5,6),jdbc.queryForList(gains,Integer.class,id));
    assertEquals("Third extra",library.one(owner,id).get("chapter"));
    assertEquals(original,jdbc.queryForList(audit,id));
    library.move(owner,new Library.Step(id,8,"undo",null,null));
    assertEquals(List.of(4,8,6),jdbc.queryForList(gains,Integer.class,id));
    library.move(owner,new Library.Step(id,9,"correct","Middle scene",5,q.reports().get(1).id()));
    library.move(owner,new Library.Step(id,10,"report","Another extra",2));
    assertNull(library.clarification(owner,id,11,null,"Middle scene"));
    library.move(owner,new Library.Step(id,11,"correct","Middle scene",null));
    assertEquals(List.of(4,5,0,0),jdbc.queryForList(gains,Integer.class,id));
    library.move(owner,new Library.Step(id,12,"undo",null,null));
    assertEquals(List.of(4,5,0,2),jdbc.queryForList(gains,Integer.class,id));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void separatePassCanRetainZeroWithoutChangingOrdinaryReports() {
    jdbc.update("insert into accounts(username,password_hash,role) values('dated-reread','fixture','USER')");
    long owner=jdbc.queryForObject("select id from accounts where username='dated-reread'",Long.class);
    long id=library.create(owner,new Library.Add("Pass reports","",null),"Import");
    library.move(owner,new Library.Step(id,0,"report","Original special",3),"Website");
    String uid=UUID.randomUUID().toString();
    reading.apply(owner,id,new Reading.Command(1,"start",null,"0","Finish",false,false,uid),"Website");
    reading.apply(owner,id,new Reading.Command(2,"report",uid,"First extra","4",false,false,UUID.randomUUID().toString()),"Website");
    reading.apply(owner,id,new Reading.Command(3,"report",uid,"Last extra","6",false,false,UUID.randomUUID().toString()),"Website");
    var q=library.clarification(owner,id,4,uid,"Opening special");
    assertEquals(2,q.reports().size());
    reading.apply(owner,id,new Reading.Command(4,"retain",uid,"Opening special","0",false,false,
        UUID.randomUUID().toString(),q.reports().getLast().id()),"Website");
    String gains="select active_gain from history where entry_id=? and activity_basis='reported' order by id";
    assertEquals(List.of(3,0,0),jdbc.queryForList(gains,Integer.class,id));
    assertEquals("Original special",library.one(owner,id).get("chapter"));
    reading.apply(owner,id,new Reading.Command(5,"undo",uid,null,null,false,false,UUID.randomUUID().toString()),"Telegram");
    assertEquals(List.of(3,4,6),jdbc.queryForList(gains,Integer.class,id));
    assertEquals("Last extra",jdbc.queryForObject("select current_label from rereads where entry_id=? and uid=?",String.class,id,uid));
    String report=q.reports().getLast().id();
    reading.apply(owner,id,new Reading.Command(6,"reduce",uid,null,"2",false,false,UUID.randomUUID().toString(),report),"Website");
    assertEquals(List.of(3,2,6),jdbc.queryForList(gains,Integer.class,id));
    assertEquals("Last extra",jdbc.queryForObject("select current_label from rereads where entry_id=? and uid=?",String.class,id,uid));
    reading.apply(owner,id,new Reading.Command(7,"undo",uid,null,null,false,false,UUID.randomUUID().toString()),"Telegram");
    assertEquals(List.of(3,4,6),jdbc.queryForList(gains,Integer.class,id));
    assertThrows(IllegalArgumentException.class,()->library.move(owner,new Library.Step(id,8,"reduce",null,1,report)));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void correctionRestoresTheLastSurvivingReadingTimeAndUndoRestoresTheNewerTime() {
    jdbc.update("insert into accounts(username,password_hash,role) values('clock-reader','fixture','USER')");
    long owner=jdbc.queryForObject("select id from accounts where username='clock-reader'",Long.class);
    long id=library.create(owner,new Library.Add("Reading clock","100",null),"Import");
    String clock="select last_read from entries where id=?";
    assertNull(jdbc.queryForObject(clock,String.class,id));
    library.move(owner,new Library.Step(id,0,"report","110",10));
    jdbc.update("update entries set last_read='2025-09-25 12:34:56' where id=?",id);
    String first=jdbc.queryForObject(clock,String.class,id);
    library.move(owner,new Library.Step(id,1,"report","120",10));
    library.move(owner,new Library.Step(id,2,"report","130",10));
    String latest=jdbc.queryForObject(clock,String.class,id);
    assertNotEquals(first,latest);
    library.move(owner,new Library.Step(id,3,"correct","105",null));
    assertEquals(first,jdbc.queryForObject(clock,String.class,id));
    library.move(owner,new Library.Step(id,4,"undo",null,null));
    assertEquals(latest,jdbc.queryForObject(clock,String.class,id));
    library.move(owner,new Library.Step(id,5,"correct","100",null));
    assertNull(jdbc.queryForObject(clock,String.class,id));
    library.move(owner,new Library.Step(id,6,"undo",null,null));
    assertEquals(latest,jdbc.queryForObject(clock,String.class,id));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void inactivitySweepCatchesUpInBatchesAndRespectsReadingAndResumeGrace() {
    jdbc.update("insert into accounts(username,password_hash,role) values('idle-reader','fixture','USER')");
    long owner=jdbc.queryForObject("select id from accounts where username='idle-reader'",Long.class);
    for(int i=0;i<53;i++)library.add(owner,new Library.Add("Quiet shelf "+i,"10",null));
    long anniversary=library.add(owner,new Library.Add("Anniversary","9",null));
    long unknown=library.add(owner,new Library.Add("Unknown date","9",null));
    long recent=library.add(owner,new Library.Add("Recent activity","9",null));
    long resumed=library.add(owner,new Library.Add("Resumed recently","9",null));
    long complete=library.add(owner,new Library.Add("Finished title","9",null));
    long active=library.add(owner,new Library.Add("Active reread","9",null));
    jdbc.update("update entries set status='Reading',last_read=timestampadd(month,-4,now()),status_since=null where owner=?",owner);
    jdbc.update("update entries set last_read=timestampadd(month,-3,current_date()) where id=?",anniversary);
    jdbc.update("update entries set last_read=null where id=?",unknown);
    jdbc.update("update entries set last_read=now() where id=?",recent);
    jdbc.update("update entries set status_since=now() where id=?",resumed);
    jdbc.update("update entries set status='Completed' where id=?",complete);
    String uid=UUID.randomUUID().toString();
    reading.apply(owner,active,new Reading.Command(0,"start",null,"0","9",false,false,uid),"Website");
    reading.apply(owner,active,new Reading.Command(1,"read",uid,"2",null,false,false,UUID.randomUUID().toString()),"Website");
    assertTrue(library.holdInactive());
    String held="select count(*) from entries where owner=? and status='On Hold'";
    assertTrue(jdbc.queryForObject(held,Integer.class,owner)<=50);
    library.holdInactive();
    library.holdInactive();
    assertEquals(54,jdbc.queryForObject(held,Integer.class,owner));
    assertEquals("On Hold",library.one(owner,anniversary).get("status"));
    assertEquals(54,jdbc.queryForObject("""
        select count(*) from history h join entries e on h.entry_id=e.id
        where e.owner=? and h.source='status' and h.origin='Automatic'
        """,Integer.class,owner));
    for(long id:List.of(unknown,recent,resumed,active))assertEquals("Reading",library.one(owner,id).get("status"));
    assertEquals("Completed",library.one(owner,complete).get("status"));
    reading.apply(owner,active,new Reading.Command(2,"undo",uid,null,null,false,false,UUID.randomUUID().toString()),"Website");
    library.holdInactive();
    assertEquals("On Hold",library.one(owner,active).get("status"));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void verifiedAwardsCannotBeReducedByCount() throws Exception {
    var f=linkedPass();
    library.move(f.reader(),new Library.Step(f.entry(),0,"set","C",null));
    assertPrefix(f,"C",3);
    assertNull(library.countOptions(f.reader(),f.entry(),1,null));
    String event=(String)library.history(f.reader(),f.entry()).getFirst().get("event_uid");
    assertThrows(IllegalArgumentException.class,()->library.move(f.reader(),new Library.Step(f.entry(),1,"reduce",null,1,event)));
  }
  @Test
  @org.springframework.transaction.annotation.Transactional
  void recheckUsesSavedIdentitiesAndNeverChangesVerifiedCredit() throws Exception {
    var f=linkedPass();
    library.move(f.reader(),new Library.Step(f.entry(),0,"set","C",null));
    var row=library.history(f.reader(),f.entry()).getFirst();
    long event=((Number)row.get("id")).longValue();
    // Receipts written by the previous V33 code did not have these two fields.
    jdbc.update("update history set credit_labels=json_remove(credit_labels,'$.countOnly','$.selectedReport') where id=?",event);
    var original=library.history(f.reader(),f.entry());
    assertEquals("match",library.checkReport(f.reader(),event).state());
    var list=f.units();
    var renamed=Map.of("label","Second","readerUrl",list.get(1).get("readerUrl"));
    jdbc.update("update release_feeds set releases=? where feed_key=?",
        jsonMapper.writeValueAsString(List.of(list.get(3),renamed,list.get(2),list.get(0))),f.key());
    var changed=library.checkReport(f.reader(),event);
    assertEquals("changed",changed.state());
    assertEquals(1,changed.renamed());
    assertTrue(changed.reordered());
    assertEquals(3,changed.recorded());
    var replacement=Map.of("label","B","readerUrl","https://mangadex.org/chapter/"+UUID.randomUUID());
    jdbc.update("update release_feeds set releases=? where feed_key=?",
        jsonMapper.writeValueAsString(List.of(list.get(3),list.get(2),replacement,list.get(0))),f.key());
    assertEquals(1,library.checkReport(f.reader(),event).missing());
    jdbc.update("update release_feeds set problem='unavailable' where feed_key=?",f.key());
    assertEquals("unavailable",library.checkReport(f.reader(),event).state());
    assertEquals(original,library.history(f.reader(),f.entry()));
    assertPrefix(f,"C",3);
    assertEquals(1,jdbc.queryForObject("select revision from entries where id=?",Integer.class,f.entry()));
    long other=jdbc.queryForObject("select id from accounts where username='admin'",Long.class);
    assertThrows(org.springframework.dao.EmptyResultDataAccessException.class,()->library.checkReport(other,event));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void countOnlyUndoSurvivesPersonalRestoreWithoutMovingPosition() throws Exception {
    jdbc.update("insert into accounts(username,password_hash,role) values('count-archive','fixture','USER')");
    long owner=jdbc.queryForObject("select id from accounts where username='count-archive'",Long.class);
    long id=library.create(owner,new Library.Add("Archive reports","100",null),"Import");
    library.move(owner,new Library.Step(id,0,"report","112",12));
    library.move(owner,new Library.Step(id,1,"report","120",8));
    var choices=library.countOptions(owner,id,2,null);
    library.move(owner,new Library.Step(id,2,"reduce",null,7,choices.reports().getLast().id()));
    var backup=jsonMapper.readValue(portability.export(owner,"json"),com.mangavault.backup.Portability.Backup.class);
    library.remove(owner,id,3);
    assertEquals(1,portability.restore(owner,backup));
    long restored=jdbc.queryForObject("select id from entries where owner=?",Long.class,owner);
    long revision=jdbc.queryForObject("select revision from entries where id=?",Long.class,restored);
    assertEquals(15,library.countOptions(owner,restored,revision,null).lifetime().intValueExact());
    library.move(owner,new Library.Step(restored,revision,"undo",null,null),"Telegram");
    assertEquals("120",library.one(owner,restored).get("chapter"));
    assertEquals(20,((Number)((Map<?,?>)reading.lifetime(owner).get("activity")).get("total")).intValue());
    assertEquals(0,jdbc.queryForObject("select count(*) from chapters where entry_id=?",Integer.class,restored));
  }
}
