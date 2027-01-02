package com.mangavault.recovery;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.mysql.MySQLContainer;

// Entirely synthetic. No provider credentials, webhooks or live recovery files.
@Testcontainers(disabledWithoutDocker=true)
class UpgradeTest {
  @Container MySQLContainer origin=new MySQLContainer("mysql:8.4");
  @Container MySQLContainer copy=new MySQLContainer("mysql:8.4");

  @ParameterizedTest
  @ValueSource(strings={"18","19","20","21","22","23","24","25","26","27","28","29","30","31","32","33","34"})
  void restoreAndUpgradeTheCopy(String version) throws Exception {
    Flyway.configure().dataSource(origin.getJdbcUrl(),origin.getUsername(),origin.getPassword()).target("18").load().migrate();
    byte[] key=new byte[32];
    var archive=new ByteArrayOutputStream();
    java.util.List<Long> before;
    try(var c=RestoreTest.open(origin);var s=c.createStatement()){
      MigrationGate.verifyLegacyClock(c);
      for(int i=1;i<=4;i++)s.executeUpdate("insert into accounts(id,username,password_hash,role) values("+i+",'fixture"+i+"','sample','"+(i==1?"ADMIN":"READER")+"')");
      s.executeUpdate("insert into catalogue(id,title,mu_id) values(123,'Blue','ab1'),(-88,'Sky',null)");
      try(var p=c.prepareStatement("insert into entries(id,owner,manga,title,title_key,chapter,last_read) values(?,?,?,?,?,'21.5a','2026-01-01 00:01:02')")){
        for(int i=1;i<=612;i++){
          p.setInt(1,i);p.setInt(2,1+i%4);
          if(i<=2)p.setInt(3,i==1?123:-88);else p.setNull(3,Types.BIGINT);
          p.setString(4,"Title "+i);p.setString(5,"title "+i);p.addBatch();
        }
        p.executeBatch();
      }
      if (!"18".equals(version)) {
        Flyway.configure().dataSource(origin.getJdbcUrl(),origin.getUsername(),origin.getPassword())
            .target(version).load().migrate();
        s.executeUpdate("update entries set status='Dropped',favorite=true where id=1");
        s.executeUpdate("insert into reader_marks(owner,manga,bookmark) values(2,123,true)");
        s.executeUpdate("insert into telegram_links(owner,chat_id,paused,menu_set) values(2,9001,true,true)");
      }
      if(Integer.parseInt(version)>=26){
        s.executeUpdate("insert into rereads(entry_id,uid,edition_key,start_label,current_label,original_target,target,full_pass,phase) values(2,uuid(),'local/','0','12.5a','20','22',1,'paused')");
        s.executeUpdate("insert into history(entry_id,previous,current_label,source,session_uid,event_uid,report_day,report_zone) select entry_id,'0',current_label,'reread',uid,uuid(),'2026-12-28','Asia/Kolkata' from rereads");
        s.executeUpdate("insert into source_registry(source_key,edition_uid,revision) select 'fixture',edition_uid,1 from catalogue where id=123");
        s.executeUpdate("insert into source_versions(source_key,config_json) values('fixture','{}')");
      }
      if(Integer.parseInt(version)>=27){
        s.executeUpdate("insert into moriarty_reader(owner,enabled,personal) values(2,0,0)");
        s.executeUpdate("insert into moriarty_actions(batch,owner,entry_id,after_revision,target) values(uuid(),2,1,1,123)");
        s.executeUpdate("insert into moriarty_usage values(utc_date(),'fixture',2,'SEARCH',1)");
      }
      if(Integer.parseInt(version)>=28){
        s.executeUpdate("insert into chapter_evidence(edition,source_key,series,label,chapter_id) values(uuid(),'mu:abc',uuid(),'001.5a',uuid())");
        s.executeUpdate("insert into moriarty_cases(batch,actor,edition,field_name,evidence,was_pinned) values(uuid(),1,uuid(),'title','Spacing',0)");
      }
      if(Integer.parseInt(version)>=29){
        s.executeUpdate("insert into background_art values('dashboard','mobile',X'00FFA5',30,70,40)");
        s.executeUpdate("update model_routes set retired=1,priority=15 where provider='groq'");
        s.executeUpdate("insert into model_calls(actor,provider,model,task,channel,outcome) values(1,'fixture','sample','SEARCH','Test','Success')");
      }
      if(Integer.parseInt(version)>=30){
        s.executeUpdate("insert into delivery_settings(name,value_json,reader) values('sample','{}',1)");
        s.executeUpdate("insert into reading_delivery(owner,channel,kind,event_key,state,due) values(1,'Email','Chapter','test','Queued',now())");
      }
      if(Integer.parseInt(version)>=33){
        s.executeUpdate("update history set credit_labels=json_object('boundary','বিশেষ ⭐','interval',json_array()) where entry_id=2 and source='reread'");
      }
      if("34".equals(version)){
        s.executeUpdate("update entries set reader_destinations=json_object('stamp',uuid(),'editions',json_object()) where id=1");
        s.executeUpdate("update catalogue set default_destinations=json_object('stamp',uuid(),'editions',json_object()) where id=123");
      }
      before=MigrationGate.counts(c);
      try(var out=VaultArchive.encode(archive,key)){MysqlSnapshot.write(c,out,stage->{});}
    }
    var sql=new ByteArrayOutputStream();
    VaultArchive.decode(new ByteArrayInputStream(archive.toByteArray()),sql,key);
    try(var c=RestoreTest.open(copy);var s=c.createStatement()){
      for(String command:sql.toString(StandardCharsets.UTF_8).replaceAll("(?m)^-- .*","").split(";\\n"))
        if(!command.isBlank())s.execute(command);
      assertEquals(before,MigrationGate.counts(c));
      var flyway=Flyway.configure().dataSource(copy.getJdbcUrl(),copy.getUsername(),copy.getPassword()).load();
      assertEquals(version,flyway.info().current().getVersion().getVersion());
      flyway.migrate();flyway.validate();
      if(Integer.parseInt(version)>=26){
        try(var r=s.executeQuery("select count(*) from history h join rereads p on h.entry_id=p.entry_id and h.session_uid=p.uid where p.phase='paused' and p.current_label='12.5a' and p.open_slot=1 and p.original_target='20' and p.target='22' and h.report_day='2026-12-28' and h.report_zone='Asia/Kolkata'")){
          assertTrue(r.next());assertEquals(1,r.getInt(1));
        }
        try(var r=s.executeQuery("select count(*) from source_versions v join source_registry r using(source_key) join catalogue c on c.edition_uid=r.edition_uid where c.id=123 and r.revision=1")){
          assertTrue(r.next());assertEquals(1,r.getInt(1));
        }
      }
      try(var r=s.executeQuery("select count(*) from moriarty_actions a join moriarty_reader m on a.owner=m.owner join moriarty_usage u on u.actor=m.owner where a.target=123 and not m.enabled and not m.personal and u.attempts=1")){
        assertTrue(r.next());assertEquals(Integer.parseInt(version)>=27?1:0,r.getInt(1));
      }
      if(Integer.parseInt(version)>=28)for(String table:java.util.List.of("chapter_evidence","moriarty_cases"))
        try(var r=s.executeQuery("select count(*) from "+table)){assertTrue(r.next());assertEquals(1,r.getInt(1));}
      if(Integer.parseInt(version)>=29){
        try(var r=s.executeQuery("select hex(content),x,y,shade,(select count(*) from model_routes where retired and priority=15),(select count(*) from model_calls) from background_art")){
          assertTrue(r.next());assertEquals("00FFA5",r.getString(1));assertEquals(30,r.getInt(2));assertEquals(70,r.getInt(3));
          assertEquals(40,r.getInt(4));assertEquals(3,r.getInt(5));assertEquals(1,r.getInt(6));
        }
      }
      if(Integer.parseInt(version)>=30)try(var r=s.executeQuery("select count(*) from reading_delivery d join delivery_settings s on s.reader=d.owner where d.state='Queued'")){
        assertTrue(r.next());assertEquals(1,r.getInt(1));
      }
      try(var r=s.executeQuery("select count(*) from entries where reading_start is not null or start_edition is not null")){
        assertTrue(r.next());assertEquals(0,r.getInt(1));
      }
      try(var r=s.executeQuery("select count(reader_destinations), (select count(default_destinations) from catalogue) from entries")){
        assertTrue(r.next());
        int expected="34".equals(version)?1:0;
        assertEquals(expected,r.getInt(1));assertEquals(expected,r.getInt(2));
      }
      if(Integer.parseInt(version)>=33)try(var r=s.executeQuery("select json_unquote(json_extract(credit_labels,'$.boundary')) from history where entry_id=2 and source='reread'")){
        assertTrue(r.next());assertEquals("বিশেষ ⭐",r.getString(1));
      }
      assertEquals("34",flyway.info().current().getVersion().getVersion());
      try(var r=s.executeQuery("select count(*) from accounts where welcome_step is not null")){
        assertTrue(r.next());assertEquals(0,r.getInt(1));
      }
      if ("19".equals(version)) {
        try(var r=s.executeQuery("""
            select count(*) from entries e
            join reader_marks m on m.owner=e.owner and m.manga=e.manga
            join telegram_links t on t.owner=e.owner
            where e.id=1 and e.status='Dropped' and e.favorite and m.bookmark
              and not e.local_bookmark and e.status_since is null
              and t.chat_id=9001 and t.paused and not t.menu_set
            """)){
          assertTrue(r.next());
          assertEquals(1,r.getInt(1));
        }
      }
      assertEquals(before,MigrationGate.counts(c));
      try(var r=s.executeQuery("select count(*),count(distinct edition_uid),(select count(*) from edition_sources) from catalogue")){
        assertTrue(r.next());assertEquals(2,r.getInt(1));assertEquals(2,r.getInt(2));assertEquals(3,r.getInt(3));
      }
      try(var r=s.executeQuery("select count(*),count(manga) from entries where chapter='21.5a' and last_read='2026-01-01 00:01:02'")){
        assertTrue(r.next());assertEquals(612,r.getInt(1));assertEquals(2,r.getInt(2));
      }
    }
  }
}
