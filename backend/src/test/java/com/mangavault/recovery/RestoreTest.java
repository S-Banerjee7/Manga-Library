package com.mangavault.recovery;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class RestoreTest {
  @Container static MySQLContainer source=new MySQLContainer("mysql:8.4");
  @Container static MySQLContainer fresh=new MySQLContainer("mysql:8.4");
  static Connection open(MySQLContainer db)throws Exception{
    return DriverManager.getConnection(db.getJdbcUrl(),db.getUsername(),db.getPassword());
  }
  @Test void authenticatedFrames()throws Exception {
    var bytes=new byte[230000];new Random(42).nextBytes(bytes);
    var k=new byte[32];var out=new ByteArrayOutputStream();
    try(var zip=VaultArchive.encode(out,k)){zip.write(bytes);}
    byte[] original=out.toByteArray();
    var restored=new ByteArrayOutputStream();
    VaultArchive.decode(new ByteArrayInputStream(original),restored,k);
    assertArrayEquals(bytes,restored.toByteArray());
    byte[] wrong=k.clone();wrong[0]=1;
    assertThrows(IOException.class,()->VaultArchive.decode(new ByteArrayInputStream(original),OutputStream.nullOutputStream(),wrong));
    for(int length:new int[]{50,original.length-1,original.length-20,original.length+1}){
      assertThrows(IOException.class,()->VaultArchive.decode(new ByteArrayInputStream(Arrays.copyOf(original,length)),OutputStream.nullOutputStream(),k));
    }
    original[100]^=1;
    assertThrows(IOException.class,()->VaultArchive.decode(new ByteArrayInputStream(original),OutputStream.nullOutputStream(),k));
  }
  @Test void verifyBeforeExpiryAndPreserveHistory()throws Exception {
    class Storage implements RecoveryStore {
      Map<String,byte[]> files=new HashMap<>();
      boolean corrupt;
      public String get(String name,java.nio.file.Path path)throws Exception{
        if(!files.containsKey(name))return null;
        java.nio.file.Files.write(path,corrupt && !name.equals(BackupLedger.FILE)?new byte[5]:files.get(name));
        return "rev";
      }
      public String put(String name,java.nio.file.Path path,String revision)throws Exception{
        files.put(name,java.nio.file.Files.readAllBytes(path));return "rev";
      }
      public void remove(String name,String rev){files.remove(name);}
    }
    var store=new Storage();byte[] k=new byte[32];var index=new BackupLedger(store,k);
    for(int i=0;i<7;i++){
      var p=new BackupLedger.Point();p.original=2;
      var temp=java.nio.file.Files.createTempFile("encrypted-test-",".mva");
      try{
        try(var out=VaultArchive.encode(java.nio.file.Files.newOutputStream(temp),k)){out.write(new byte[2]);}
        index.history.addFirst(p);
        if(i==5){
          store.corrupt=true;
          assertThrows(IOException.class,()->index.publish(p,temp,unused->{}));p.status="failed";
          store.corrupt=false;
          assertEquals(5,index.available().size());
          for(var available:index.available())assertTrue(store.files.containsKey(available.filename));
        }else index.publish(p,temp,unused->{});
      }finally{java.nio.file.Files.deleteIfExists(temp);}
    }
    var saved=new BackupLedger(store,k);
    assertEquals(7,saved.history.size());assertEquals(5,saved.available().size());
    assertEquals("expired",saved.history.getLast().status);
    assertFalse(store.files.containsKey(saved.history.getLast().filename));
  }
  @Test void restoreIntoDifferentServer()throws Exception {
    Flyway.configure().dataSource(source.getJdbcUrl(),source.getUsername(),source.getPassword()).target("12").load().migrate();
    var key=new byte[32];
    var encrypted=new ByteArrayOutputStream();
    try(var c=open(source);var s=c.createStatement()){
      s.executeUpdate("insert into accounts(id,username,password_hash,role) values(444,'sample','fixture','READER')");
      s.executeUpdate("insert into entries(id,owner,title,title_key,chapter,position_num,favorite) values(5,444,'星🌟','sample','21.5',21.5,1)");
      s.executeUpdate("insert into telegram_links(owner,slot,chat_id) values(444,2,80001)");
      s.executeUpdate("insert into history(entry_id,previous,current_label,source) values(5,'0','21.5','manual')");
      s.executeUpdate("update accounts set display_name='Test Reader',avatar='aGk=' where id=444");
      s.executeUpdate("insert into comments(topic,author,body,spoiler) values('series:5',444,'Synthetic reply',false)");
      s.executeUpdate("insert into lily_tracking values(5)");
      s.executeUpdate("insert into artwork(entry_id,image) values(5,'aGk=')");
      var inventory=MigrationGate.counts(c);
      assertTrue(MigrationGate.grants(c));
      Flyway.configure().dataSource(source.getJdbcUrl(),source.getUsername(),source.getPassword()).load().migrate();
      assertEquals(inventory,MigrationGate.counts(c));
      var jdbc=new org.springframework.jdbc.core.JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
          source.getJdbcUrl(),source.getUsername(),source.getPassword()));
      assertEquals(1,jdbc.queryForObject("select count(*) from accounts where id=444 and welcome_step is null",Integer.class));
      jdbc.update("update accounts set welcome_step=6 where id=444");
      int[] runs={0};
      var scheduler=new RecoveryService(jdbc,null,null){
        @Override public boolean configured(){return true;}
        @Override public boolean start(long owner,String origin,java.util.function.Consumer<String> done){
          runs[0]++; announce(origin,"Backup verified"); done.accept("Backup verified");return true;
        }
      };
      var seventh=java.time.LocalDate.of(2026,12,7);
      jdbc.update("insert into accounts(username,password_hash,role) values('scheduleadmin','fixture','ADMIN')");
      scheduler.runDue(seventh);
      assertEquals(0,runs[0]);
      scheduler.schedule(true);
      scheduler.runDue(seventh.minusDays(1));
      assertEquals(0,runs[0]);
      scheduler.runDue(seventh);
      jdbc.update("update backup_schedule set retry_after=null");
      scheduler.runDue(seventh.plusDays(1));
      assertEquals(1,runs[0]);
      scheduler.runDue(seventh.plusMonths(1).plusDays(2));
      assertEquals(2,runs[0]);
      scheduler.schedule(false);
      assertEquals(2,jdbc.queryForObject("select count(*) from notifications where message like 'Dropbox backup %' and owner=(select id from accounts where username='scheduleadmin')",Integer.class));
      jdbc.update("update backup_schedule set enabled=1,observed_month='2027-01',completed_month='2027-01'");
      scheduler.observeSchedule(java.time.YearMonth.of(2027,3));
      scheduler.observeSchedule(java.time.YearMonth.of(2027,3));
      assertEquals("2027-02 through 2027-02",jdbc.queryForObject("select last_gap from backup_schedule",String.class));
      assertEquals(1,jdbc.queryForObject("select count(*) from notifications where message like '%No scheduled verification%' and owner=(select id from accounts where username='scheduleadmin')",Integer.class));
      scheduler.schedule(false);
      scheduler.announce("Website","Stopped during Checking remote copy. secret");
      assertEquals(1,jdbc.queryForObject("select count(*) from notifications where message like 'Dropbox backup %uploaded but verification failed%' and message not like '%secret%' and owner=(select id from accounts where username='scheduleadmin')",Integer.class));
      jdbc.update("delete from accounts where username='scheduleadmin'");
      s.executeUpdate("update history set origin='Telegram' where entry_id=5");
      s.executeUpdate("insert into reading_delivery(owner,channel,kind,event_key,state,due,attempts) values(444,'Email','Chapter','fixture','Retry',now(),1),(444,'Website','Chapter','fixture','Published',now(),0),(444,'Telegram','Chapter','fixture','Uncertain',now(),1)");
      s.executeUpdate("insert into access_tokens values(repeat('a',64),'reset',444,'sample@example.org',timestampadd(minute,5,now()))");
      s.executeUpdate("update lily_features set enabled=1,revision=2 where capability='Documents'");
      try(var writer=VaultArchive.encode(encrypted,key)){
        MysqlSnapshot.write(c,writer,stage->{
          if(stage.startsWith("Exporting table 1 of "))try(var live=open(source);var q=live.createStatement()){
            q.executeUpdate("update entries set chapter='25' where id=5");
          } catch(Exception e){throw new AssertionError(e);}
        });
      }
    }
    var sql=new ByteArrayOutputStream();
    VaultArchive.decode(new ByteArrayInputStream(encrypted.toByteArray()),sql,key);
    try(var c=open(fresh);var s=c.createStatement()){
      for(String command:sql.toString("UTF-8").replaceAll("(?m)^-- .*","").split(";\\n"))
        if(!command.isBlank())s.execute(command);
      try(var r=s.executeQuery("select a.password_hash,h.origin,w.image from accounts a join entries e on e.owner=a.id join history h on h.entry_id=e.id join artwork w on w.entry_id=e.id where e.id=5")){
        assertTrue(r.next());assertEquals("fixture",r.getString(1));assertEquals("Telegram",r.getString(2));
        assertEquals("aGk=",r.getString(3));
      }
      try(var delivery=s.executeQuery("select group_concat(concat(channel,state,attempts) order by channel) from reading_delivery where owner=444")){
        assertTrue(delivery.next());assertEquals("EmailRetry1,TelegramUncertain1,WebsitePublished0",delivery.getString(1));
      }
      try(var codes=s.executeQuery("select count(*) from access_tokens")){assertTrue(codes.next());assertEquals(0,codes.getInt(1));}
      try(var feature=s.executeQuery("select revision from lily_features where enabled and capability='Documents'")){assertTrue(feature.next());assertEquals(2,feature.getInt(1));}
      try(var profile=s.executeQuery("select display_name,avatar,body,welcome_step from accounts join comments on author=accounts.id where accounts.id=444")){
        assertTrue(profile.next());assertEquals("Test Reader",profile.getString(1));
        assertEquals("aGk=",profile.getString(2));assertEquals("Synthetic reply",profile.getString(3));
        assertEquals(6,profile.getInt(4));
      }
      try(var view=s.executeQuery("select count(*) from reading_sources")){assertTrue(view.next());}
      try(var r=s.executeQuery("select e.title,e.chapter,e.favorite,l.slot from entries e join telegram_links l on l.owner=e.owner join lily_tracking t on t.entry_id=e.id join history h on h.entry_id=e.id where e.id=5")){
        assertTrue(r.next());assertEquals("星🌟",r.getString(1));assertEquals("21.5",r.getString(2));
        assertTrue(r.getBoolean(3));assertEquals(2,r.getInt(4));
      }
    }
    Flyway.configure().dataSource(fresh.getJdbcUrl(),fresh.getUsername(),fresh.getPassword()).load().validate();
  }
}
