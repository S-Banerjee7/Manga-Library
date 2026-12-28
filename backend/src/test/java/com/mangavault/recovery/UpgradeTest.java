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
  @ValueSource(strings={"18","19","20","21","22","23","24","25"})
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
      assertEquals("26",flyway.info().current().getVersion().getVersion());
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
