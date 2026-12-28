package com.mangavault.recovery;

import com.mangavault.auth.Owner;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/admin/database")
@RequiredArgsConstructor
public class RecoveryService {
  static String megabytes(long bytes) {
    return bytes > 0 && bytes < 10_000 ? "<0.01 MB" : String.format(Locale.ROOT, "%.2f MB", bytes / 1_000_000d);
  }
  final JdbcTemplate db;
  final Environment env;
  final Owner owner;
  private final AtomicBoolean busy=new AtomicBoolean();
  volatile String stage="Idle";
  static final ZoneId IST=ZoneId.of("Asia/Kolkata");
  static final String[] REQUIRED={"BACKUP_KEY","DROPBOX_APP_KEY","DROPBOX_APP_SECRET","DROPBOX_REFRESH_TOKEN"};
  String setting(String key){return env.getProperty(key,"").strip();}
  public boolean configured(){
    if(Arrays.stream(REQUIRED).anyMatch(k->setting(k).isBlank()))return false;
    try{VaultArchive.key(setting("BACKUP_KEY"));return true;}catch(IllegalArgumentException e){return false;}
  }
  BackupLedger ledger()throws Exception{
    if(!configured())throw new IOException();
    return new BackupLedger(new DropboxStore(setting("DROPBOX_APP_KEY"),setting("DROPBOX_APP_SECRET"),
        setting("DROPBOX_REFRESH_TOKEN")),VaultArchive.key(setting("BACKUP_KEY")));
  }
  @GetMapping("/health")
  public Map<String,Object> health(){
    long start=System.nanoTime();
    var status=new LinkedHashMap<String,Object>();
    status.put("checked",System.currentTimeMillis());
    status.put("provider",setting("DB_PROVIDER").isBlank()?
        (setting("spring.datasource.url").contains(".enzonic.")?"Enzonic":"MySQL"):setting("DB_PROVIDER"));
    try {
      var identities=db.queryForMap("select database() schema_name,version() mysql_version");
      status.put("latency",(System.nanoTime()-start)/1000000);
      status.putAll(identities);
      status.put("migration",db.queryForObject("select version from flyway_schema_history where success=1 and version is not null order by installed_rank desc limit 1",String.class));
      status.putAll(db.queryForMap("select (select count(*) from accounts) accounts,(select count(*) from entries) entries"));
      var tables=db.queryForList("""
          select table_name label,table_rows records,coalesce(data_length,0)+coalesce(index_length,0) bytes
          from information_schema.tables where table_schema=database() order by bytes desc,table_name
          """);
      status.put("tables",tables);
      for(String key:List.of("bytes","records"))status.put(key,tables.stream().mapToLong(t->t.get(key) instanceof Number n?n.longValue():0L).sum());
      status.put("quota",env.getProperty("DB_QUOTA_BYTES",Long.class,0L));
      status.put("online",true);
    } catch(RuntimeException e){status.put("online",false);}
    return status;
  }
  @GetMapping("/progress")
  public Map<String,Object> progress(){
    return Map.of("running",busy.get(),"stage",stage,"configured",configured(),"keep",BackupLedger.KEEP,"monthly",db.queryForObject("select enabled from backup_schedule where id=1",Boolean.class));
  }
  @PostMapping("/monthly")
  void schedule(@RequestParam boolean enabled){
    if(enabled&&!configured())throw new IllegalArgumentException("Configure backup storage first.");
    db.update("update backup_schedule set observed_month=if(enabled=?,observed_month,?),enabled=? where id=1",
        enabled,enabled?YearMonth.now(IST).toString():null,enabled);
  }

  @org.springframework.scheduling.annotation.Scheduled(initialDelay=45000,fixedDelay=900000)
  public void monthly(){
    if(busy.get())return;
    var today=LocalDate.now(IST);
    observeSchedule(YearMonth.from(today));
    if(configured())runDue(today);
  }
  void observeSchedule(YearMonth current){
    var schedules=db.queryForList("select observed_month,completed_month from backup_schedule where id=1 and enabled");
    if(schedules.isEmpty())return;
    var row=schedules.getFirst();
    if(row.get("observed_month")==null){
      db.update("update backup_schedule set observed_month=? where id=1 and enabled and observed_month is null",current.toString());
      return;
    }
    YearMonth prior=YearMonth.parse((String)row.get("observed_month"));
    if(!prior.isBefore(current))return;
    YearMonth first=prior.toString().equals(row.get("completed_month"))?prior.plusMonths(1):prior;
    String gap=first.isBefore(current)?first+" through "+current.minusMonths(1):null;
    if(db.update("""
        update backup_schedule set observed_month=?,last_gap=coalesce(?,last_gap)
        where id=1 and enabled and observed_month=? and completed_month <=> ?
        """,current.toString(),gap,prior.toString(),row.get("completed_month"))==1 && gap!=null)
      db.update("insert into notifications(owner,message) select id,? from accounts where role='ADMIN' and not banned",
          "Dropbox backup · No scheduled verification recorded for "+gap+". Check the latest verified recovery point.");
  }
  void runDue(LocalDate today){
    String month=YearMonth.from(today).toString();
    if(today.getDayOfMonth()<7)return;
    var admins=db.queryForList("select id from accounts where role='ADMIN' and not banned order by id limit 1",Long.class);
    if(admins.isEmpty())return;
    // Claim atomically across overlapping instances. Retry interrupted jobs after the lease.
    if(db.update("""
        update backup_schedule set retry_after=timestampadd(hour,6,utc_timestamp())
        where id=1 and enabled and (completed_month is null or completed_month<?)
        and (retry_after is null or retry_after<=utc_timestamp())
        """,month)!=1)return;
    start(admins.getFirst(),"Monthly",message->{
      boolean verified=message.startsWith("Backup verified");
      if(verified)db.update("update backup_schedule set completed_month=?,retry_after=null where id=1",month);
    });
  }
  @GetMapping("/history")
  public Map<String,Object> history(){
    if(!configured())return Map.of("points",List.of(),"warning","Configure independent storage and a recovery key first.");
    try{
      var data=ledger();
      return Map.of("points",data.history,"warning",data.history.stream().anyMatch(p->p.status.equals("running")) && !busy.get()?
          "Unfinished attempt. Check storage. The next backup will reconcile interrupted jobs.":"");
    }catch(Exception e){return Map.of("warning","History unavailable. Check Dropbox access and the recovery key. Existing copies are unchanged.");}
  }
  @GetMapping("/download/{id}")
  void download(@PathVariable UUID id,HttpServletResponse response)throws Exception{
    if(!configured())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    var temp=Files.createTempFile("offline-",".mva");
    try {
      var data=ledger();
      var point=data.available().stream().filter(p->p.id.equals(id.toString())).findFirst()
          .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
      data.verify(point,temp);
      response.setContentType("application/octet-stream");
      response.setHeader("Cache-Control","private, no-store");
      response.setHeader("Content-Disposition","attachment; filename=\""+point.filename+"\"");
      response.setContentLengthLong(point.size);
      Files.copy(temp,response.getOutputStream());
    }catch(ResponseStatusException e){throw e;}
    catch(Exception e){if(!response.isCommitted())response.sendError(502,"Could not verify the stored copy");}
    finally{Files.deleteIfExists(temp);}
  }
  @PostMapping("/backup")
  Map<String,Object> create(){
    if(!start(owner.id(),"Website",unused->{}))throw new ResponseStatusException(busy.get()?HttpStatus.CONFLICT:HttpStatus.SERVICE_UNAVAILABLE);
    return progress();
  }
  public boolean start(long id,String origin,Consumer<String> notify){
    if(!configured() || !busy.compareAndSet(false,true))return false;
    stage="Starting";
    Thread.startVirtualThread(()->{
      String message;
      try {message=run(id,origin);}
      catch(Exception failure){message="Backup could not start. Check database access, storage and key configuration.";}
      stage=message;
      try {announce(origin,message);}catch(RuntimeException ignored){/* separate from archive integrity */}
      finally {busy.set(false);}
      try {notify.accept(message);}catch(RuntimeException ignored){/* status remains available */}
    });
    return true;
  }
  void announce(String origin,String outcome){
    String kind=switch(origin){
      case "Monthly" -> "Scheduled";
      case "Website","Telegram" -> origin;
      default -> "Administrative";
    };
    String status=outcome.startsWith("Backup verified")?"uploaded and verified":
        outcome.contains("Stopped during Checking remote copy.")?"uploaded but verification failed":
        "failed or could not be verified";
    db.update("insert into notifications(owner,message) select id,? from accounts where role='ADMIN' and not banned",
        "Dropbox backup · "+kind+" · "+status+". See Database & Backup.");
  }

  static class Counter extends FilterOutputStream {
    long size;
    Counter(OutputStream target){super(target);}
    public void write(int value)throws IOException{out.write(value);size++;}
    public void write(byte[] data,int off,int len)throws IOException{out.write(data,off,len);size+=len;}
  }
  // Invoked outside the web controller for a hosted pre-upgrade recovery point.
  String administrativeBackup(long id,String origin)throws Exception{
    String result="Backup failed";
    try{
      result=run(id,origin);
      return result;
    }finally{
      try {announce(origin,result);}catch(RuntimeException ignored){/* outcome belongs to the archive */}
    }
  }

  String run(long id,String origin)throws Exception{
    var point=new BackupLedger.Point();
    point.origin=origin;
    point.actor=db.queryForObject("select username from accounts where id=? and role='ADMIN' and not banned",String.class,id);
    stage="Opening independent history";
    String url=setting("spring.datasource.url");
    String user=setting("BACKUP_DB_USER");
    String pass=env.getProperty(user.isEmpty()?"spring.datasource.password":"BACKUP_DB_PASSWORD","");
    if(user.isEmpty())user=setting("spring.datasource.username");
    BackupLedger data=null;
    Path temp=Files.createTempFile("recovery-",".mva");
    try {
      stage="Checking database TLS and access";
      if(!url.startsWith("jdbc:mysql://") || !url.contains("?") ||
          !Arrays.stream(url.substring(url.indexOf('?')+1).split("&"))
              .filter(k->k.toLowerCase(Locale.ROOT).startsWith("sslmode=")).toList()
              .equals(List.of("sslMode=VERIFY_IDENTITY")))
        throw new IOException("Database certificate verification required");
      // An unpooled connection releases the advisory lock even on error or shutdown.
      try(var c=DriverManager.getConnection(url,user,pass);var s=c.createStatement()){
        try(var lock=s.executeQuery("select get_lock(concat('mv:',left(sha2(database(),256),48)),0)")){
          if(!lock.next()||lock.getInt(1)!=1)return "Another backup holds the database lock.";
        }
        data=ledger();
        for(var old:data.history)if(old.status.equals("running")){
          old.status="failed";old.reason="Interrupted before verification was recorded";
        }
        data.history.addFirst(point);
        data.persist();
        stage="Checking schema visibility";
        var expected=new TreeSet<>(db.queryForList(
            "select table_name from information_schema.tables where table_schema=database()",String.class));
        var visible=new TreeSet<String>();
        try(var result=s.executeQuery("select table_name from information_schema.tables where table_schema=database()")){
          while(result.next())visible.add(result.getString(1));
        }
        if(!visible.equals(expected))throw new SQLException("The backup account cannot see the application schema");
        stage="Reading snapshot";
        try(var out=new Counter(VaultArchive.encode(Files.newOutputStream(temp),data.key))){
          MysqlSnapshot.write(c,out,label->stage=label);
          point.original=out.size;
        }
        data.publish(point,temp,label->stage=label);
      }
    } catch(Exception failure){
      if(data==null)throw failure;
      if(point.status.equals("verified") && data.committed) {
        return "Backup verified · "+megabytes(point.size)+" · "+point.duration+" ms · "+
            Instant.ofEpochMilli(point.created).atZone(IST)+" · Check the database connection.";
      }
      point.status="failed";
      point.reason="Stopped during "+stage+". Check MySQL grants, verified TLS, free space, file size and storage permissions.";
      point.duration=System.currentTimeMillis()-point.created;
      if(!data.history.contains(point))data.history.addFirst(point);
      try{data.persist();}catch(Exception unavailable){point.reason+=" History write unavailable.";}
    } finally {Files.deleteIfExists(temp);}
    return "Backup "+point.status+" · "+Instant.ofEpochMilli(point.created).atZone(IST).toLocalDateTime().withNano(0)+
        " IST · "+point.duration+" ms · "+megabytes(point.size)+". "+point.reason;
  }
  public String staffStatus(String command){
    if(command.equals("/dbstatus"))return "🟢 Database connected. The library is responding.";
    if(busy.get())return "🗄 Backup in progress.";
    if(!configured())return "Backup service unavailable.";
    try{
      var points=ledger().available();
      return "🗄 "+points.size()+" verified recovery points available. Recovery is restricted to administrators.";
    }catch(Exception unavailable){return "Recovery status unavailable.";}
  }
  public String report(String command){
    if(command.equals("/dbstatus")){
      var h=health();
      return Boolean.TRUE.equals(h.get("online"))?"MySQL · "+h.get("latency")+" ms · schema v"+h.get("migration")+
        "\n"+h.get("accounts")+" accounts · "+h.get("entries")+" entries across all libraries\nEstimated storage · "+megabytes(((Number)h.get("bytes")).longValue()):"Database health unavailable.";
    }
    if(busy.get())return "🗄 "+stage;
    if(!configured())return "Independent storage is not configured yet.";
    try{
      var data=ledger();
      var points=data.available();
      StringBuilder result=new StringBuilder("🗄 ").append(stage).append("\n").append(points.size()).append(" available · ")
        .append(data.history.size()).append(" attempts · ").append(data.history.stream().filter(p->p.status.equals("failed")).count()).append(" failed");
      for(var p:command.equals("/backups")?points:data.history.stream().limit(1).toList())
        result.append("\n").append(Instant.ofEpochMilli(p.created).atZone(IST).toLocalDateTime().withNano(0)).append(" IST · ").append(p.status).append(" · ").append(megabytes(p.size));
      return result.toString();
    }catch(Exception e){return stage+"\nRecovery history unavailable.";}
  }
}
