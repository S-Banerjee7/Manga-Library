package com.mangavault.recovery;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.flywaydb.core.Flyway;

/** Check an existing Render installation before crossing the V12 boundary. No DDL in preflight. */
@Component
record MigrationGate(Environment env) implements FlywayMigrationStrategy {
  static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(MigrationGate.class);
  static List<Long> counts(Connection c)throws SQLException{
    try(var s=c.createStatement();var rs=s.executeQuery("""
        select count(*),count(display_name),count(avatar),(select count(*) from comments),
        (select count(*) from entries),(select count(*) from history),(select count(*) from telegram_links)
        from accounts
        """)){
      rs.next();
      List<Long> result=new ArrayList<>();
      for(int i=1;i<=7;i++)result.add(rs.getLong(i));
      return result;
    }
  }
  static boolean grants(Connection c)throws SQLException {
    String db=c.getCatalog();
    Set<String> needed=new HashSet<>(List.of("ALTER","CREATE","INDEX","INSERT","UPDATE","SELECT","DELETE","REFERENCES"));
    try(var s=c.createStatement();var rs=s.executeQuery("SHOW GRANTS")){
      while(rs.next()){
        String line=rs.getString(1).replace("\u0060","").replace("\\_","_");
        int on=line.indexOf(" ON "),end=line.indexOf(" TO ");
        if(!line.startsWith("GRANT ")||on<0||end<on)continue;
        String scope=line.substring(on+4,end);
        if(!scope.equals("*.*")&&!scope.equals(db+".*"))continue;
        String rights=line.substring(6,on);
        if(rights.equals("ALL PRIVILEGES"))return true;
        needed.removeAll(Arrays.asList(rights.split(", *")));
      }
    }
    return needed.isEmpty();
  }
  String setting(String key){return env.getProperty(key,"").strip();}
  static void verifyLegacyClock(Connection c)throws SQLException{
    try(var s=c.createStatement()){
      s.execute("SET SESSION time_zone = DEFAULT");
      try(var r=s.executeQuery("SELECT TIMESTAMPDIFF(SECOND, UTC_TIMESTAMP(), NOW())")){
        if(!r.next() || r.getInt(1)!=0 || r.wasNull())throw new SQLException();
      }finally{s.execute("SET SESSION time_zone = '+00:00'");}
    }
  }
  void verify()throws Exception{
    var ledger=new BackupLedger(new DropboxStore(setting("DROPBOX_APP_KEY"),setting("DROPBOX_APP_SECRET"),
      setting("DROPBOX_REFRESH_TOKEN")),VaultArchive.key(setting("BACKUP_KEY")));
    var latest=ledger.available().getFirst();
    var temp=Files.createTempFile("verify-",".mva");
    try{ledger.verify(latest,temp);}finally{Files.deleteIfExists(temp);}
  }
  public void migrate(Flyway flyway){
    if(setting("RENDER_EXTERNAL_URL").isEmpty()){
      flyway.migrate();
      return;
    }
    var ds=flyway.getConfiguration().getDataSource();
    List<Long> before=null;
    String check="TLS";
    try(var c=ds.getConnection();var s=c.createStatement()){
      try(var rs=s.executeQuery("show session status like 'Ssl_cipher'")){
        if(!rs.next()||rs.getString(2).isEmpty()||!Arrays.stream(setting("spring.datasource.url").split("[?&]"))
            .filter(k->k.toLowerCase(Locale.ROOT).startsWith("sslmode=")).toList().equals(List.of("sslMode=VERIFY_IDENTITY")))
          throw new SQLException();
      }
      check="schema";
      var current=flyway.info().current();
      if(current==null && !setting("BACKUP_KEY").isEmpty())throw new SQLException();
      if(current!=null && Set.of("16","17","18","19","20","21").contains(current.getVersion().getVersion())){
        check="migration permissions";
        if(!grants(c))throw new SQLException();
        check="legacy database clock";
        verifyLegacyClock(c);
        LOG.info("Migration preflight verified TLS, grants and current UTC database default");
        before=counts(c);
        check="pre-upgrade recovery point";
        var db=new org.springframework.jdbc.core.JdbcTemplate(ds);
        long admin=db.queryForObject("select id from accounts where role='ADMIN' and not banned order by id limit 1",Long.class);
        String outcome=new RecoveryService(db,env,null).run(admin,"Before V22");
        if(!outcome.startsWith("Backup verified"))throw new SQLException();
        LOG.info("Pre-V22 recovery point verified");
      }
      if(current!=null && "12".equals(current.getVersion().getVersion())){
        check="migration permissions";
        if(!grants(c))throw new SQLException();
        check="independent archive";
        verify();
        if(Boolean.parseBoolean(setting("V12_CUTOVER_BACKUP"))){
          check="final V12 snapshot";
          var db=new org.springframework.jdbc.core.JdbcTemplate(ds);
          long admin=db.queryForObject("select id from accounts where role='ADMIN' and banned=false order by id limit 1",Long.class);
          var service=new RecoveryService(db,env,null);
          String outcome=service.run(admin,"Manual domain cutover");
          if(!outcome.startsWith("Backup verified"))throw new SQLException();
          LOG.info("Cutover archive verified");
        }
        check="reader inventory";
        before=counts(c);
        LOG.info("Migration gate passed TLS, grants and independent archive verification");
      }
    }catch(Exception failure){
      throw new IllegalStateException("Migration paused during "+check+". Check the private recovery guide.");
    }
    flyway.migrate();
    if(before!=null){
      try(var c=ds.getConnection()){
        if(!before.equals(counts(c)))throw new SQLException();
        try(var s=c.createStatement();var r=s.executeQuery("select count(*) from catalogue where edition_uid is null")){
          if(!r.next()||r.getLong(1)!=0)throw new SQLException();
        }
        LOG.info("Catalogue identity backfill verified");
        LOG.info("Migration inventory verified for readers, profiles, comments, entries, history and Lily");
      }catch(SQLException changed){
        throw new IllegalStateException("Review inventory after migration before enabling traffic.");
      }
    }
  }
}
