package com.mangavault.recovery;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.mysql.MySQLContainer;

// Entirely synthetic. No provider credentials, webhooks or live recovery files.
@Testcontainers(disabledWithoutDocker=true)
class UpgradeTest {
  @Container static MySQLContainer origin=new MySQLContainer("mysql:8.4");
  @Container static MySQLContainer copy=new MySQLContainer("mysql:8.4");

  @Test void restoreV18AndUpgradeTheCopy() throws Exception {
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
      assertEquals("18",flyway.info().current().getVersion().getVersion());
      flyway.migrate();flyway.validate();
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
