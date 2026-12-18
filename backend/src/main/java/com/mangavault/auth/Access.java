package com.mangavault.auth;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.time.*;
import java.security.*;
import com.github.benmanes.caffeine.cache.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class Access {
  final Owner owner;
  final Profiles profiles;
  final Mail mail;
  final JdbcTemplate db;
  final Moderation moderation;
  final BCryptPasswordEncoder encoder;
  final Cache<String,Boolean> sent=Caffeine.newBuilder().maximumSize(500).expireAfterWrite(Duration.ofMinutes(2)).build();
  final Cache<Long,AtomicInteger> budget=Caffeine.newBuilder().maximumSize(3).expireAfterWrite(Duration.ofMinutes(2)).build();
  final AtomicLong failures=new AtomicLong();
  static String hash(String code){
    try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
    catch(NoSuchAlgorithmException e){throw new IllegalStateException();}
  }
  long mailErrors(){return failures.get();}
  void limit(){
    if(budget.get(Instant.now().getEpochSecond()/60,k->new AtomicInteger()).incrementAndGet()>20)
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS);
  }
  String mode(){return db.queryForObject("select mode from access_config where id=1",String.class);}
  @GetMapping("/access/options")
  Object options(){return Map.of("mode",mode(),"email",mail.ready());}
  record Form(String email,String purpose,String code,String username,String password){}
  void password(long id,String value){
    if(value==null||value.length()>100||!encoder.matches(value,db.queryForObject(
      "select password_hash from accounts where id=? for update",String.class,id)))
      throw new IllegalArgumentException("Check your current password.");
  }
  // Gmail aliases share a single account identity. Preserve the authenticated sender as configured.
  static String address(String raw){
    String email=Objects.toString(raw,"").strip().toLowerCase(Locale.ROOT);
    if(email.length()>254||!email.matches("[a-z0-9.]{1,64}(?:\\+[a-z0-9._+-]{1,64})?@(?:gmail|googlemail)\\.com"))
      throw new IllegalArgumentException("Enter a Gmail address.");
    String local=email.split("[+@]",2)[0].replace(".","");
    if(local.isEmpty())throw new IllegalArgumentException("Check your Gmail address.");
    return local+"@gmail.com";
  }
  void issue(String raw,String purpose,Long id){
    String email=address(raw);
    if(!mail.ready())throw new IllegalArgumentException("Email is not configured.");
    if(sent.asMap().putIfAbsent(purpose+"|"+email,true)!=null)return;
    Thread.startVirtualThread(()->{
      try{
        Long account=id;
        if(purpose.equals("reset")){
          var users=db.queryForList("select id from accounts where verified_email=? and not banned",Long.class,email);
          if(users.isEmpty())return;
          account=users.getFirst();
        }else if(db.queryForObject("select count(*) from accounts where verified_email=?",Integer.class,email)>0)return;
        String token=UUID.randomUUID().toString().replace("-","");
        db.update("delete from access_tokens where expires<now() or (purpose=? and mailbox=?)",purpose,email);
        db.update("insert into access_tokens values(?,?,?,?,timestampadd(minute,20,now()))",hash(token),purpose,account,email);
        mail.send(email,purpose,token);
      }catch(Exception unavailable){failures.incrementAndGet();}
    });
  }
  @PostMapping("/access/request")
  void request(@RequestBody Form f){
    limit();
    if(!"reset".equals(f.purpose)&&!("register".equals(f.purpose)&&mode().equals("public")))
      throw new IllegalArgumentException("Registration is closed.");
    issue(f.email,f.purpose,null);
  }
  @PostMapping("/admin/access")
  @Transactional
  void config(@RequestBody Form f){
    if("invite".equals(f.purpose)&&f.email!=null){
      if(!mode().equals("invite"))throw new IllegalArgumentException("Choose invitation mode first.");
      issue(f.email,"invite",null);
    }else{
      if(!Set.of("invite","public","closed").contains(f.purpose)||(!mail.ready()&&!f.purpose.equals("closed")))
        throw new IllegalArgumentException("Configure email first.");
      db.update("update access_config set mode=? where id=1",f.purpose);
      db.update("delete from access_tokens where purpose in ('invite','register')");
    }
    moderation.log(null,"registration",f.purpose);
  }
  @PostMapping("/account/email")
  @Transactional
  void bind(@RequestBody Form f){
    limit();
    long id=owner.id();
    password(id,f.password);
    if(Objects.toString(f.code,"").isBlank()){issue(f.email,"bind",id);return;}
    var row=redeem(f.code);
    if(!"bind".equals(row.get("purpose"))||!Objects.equals(row.get("account_id"),id))throw invalid();
    db.update("update accounts set verified_email=?,email_general=false,email_chapters='off' where id=?",address((String)row.get("mailbox")),id);
    db.update("delete from access_tokens where account_id=?",id);
    db.update("insert into notifications(owner,message) values(?,'Your verified email was updated.')",id);
  }
  IllegalArgumentException invalid(){return new IllegalArgumentException("Invalid or expired code.");}
  Map<String,Object> redeem(String code){
    if(code==null||!code.matches("[0-9a-f]{32}"))throw invalid();
    var result=db.queryForList("select * from access_tokens where digest=? and expires>now() for update",hash(code));
    if(result.isEmpty())throw invalid();
    db.update("delete from access_tokens where digest=?",hash(code));
    return result.getFirst();
  }
  @PostMapping("/access/complete")
  @Transactional
  void complete(@RequestBody Form f){
    limit();
    var row=redeem(f.code);
    String purpose=(String)row.get("purpose");
    if(!purpose.equals(f.purpose))throw invalid();
    String email=address((String)row.get("mailbox"));
    if(purpose.equals("reset")){
      Profiles.check(f.password);
      Object id=row.get("account_id");
      if(db.update("update accounts set password_hash=?,session_version=session_version+1 where id=? and verified_email=? and not banned",
            encoder.encode(f.password),id,email)!=1)throw invalid();
      db.update("delete from telegram_links where owner=?",id);
      db.update("delete from access_tokens where account_id=?",id);
    }else{
      String state=db.queryForObject("select mode from access_config where id=1 for update",String.class);
      if(!(purpose.equals("register")&&state.equals("public")||purpose.equals("invite")&&state.equals("invite")))throw invalid();
      profiles.create(new Profiles.Create(f.username,f.password));
      if(db.update("update accounts set verified_email=? where username=?",email,f.username.strip().toLowerCase(Locale.ROOT))!=1)throw invalid();
      db.update("insert into notifications(owner,message) select id,'A new reader joined.' from accounts where role='ADMIN'");
    }
  }
  record Delivery(boolean general,String chapters){}
  @PostMapping("/account/delivery")
  @Transactional
  void delivery(@RequestBody Delivery f){
    if(f.chapters==null||!Set.of("off","library","favorites","tracked").contains(f.chapters))
      throw new IllegalArgumentException("Choose a chapter list.");
    if(!mail.ready() && (f.general||!f.chapters.equals("off")))
      throw new IllegalArgumentException("Email unavailable. Disable both options together.");
    long id=owner.id();
    if(db.update("""
        update accounts set
          email_notice_id=if(email_general=?,email_notice_id,(select coalesce(max(id),0) from notifications where owner=?)),
          email_release_id=if(email_chapters=?,email_release_id,(select coalesce(max(id),0) from lily_inbox where owner=?)),
          email_general=?,email_chapters=?,email_retry=null
        where id=? and verified_email is not null and not banned
        """,f.general,id,f.chapters,id,f.general,f.chapters,id)!=1)
      throw new IllegalArgumentException("Verify a Gmail address first.");
  }
  @PostMapping("/account/delete")
  @Transactional
  void remove(@RequestBody Form f){
    limit();long id=owner.id();password(id,f.password);
    if(db.queryForObject("select count(*) from accounts where id=? and username=? and role<>'ADMIN'",Integer.class,id,f.username)!=1)
      throw new IllegalArgumentException("Verify your username. The administrator account is protected.");
    moderation.purge(id);
    db.update("insert into notifications(owner,message) select id,'A reader deleted their account.' from accounts where role='ADMIN'");
  }
}
