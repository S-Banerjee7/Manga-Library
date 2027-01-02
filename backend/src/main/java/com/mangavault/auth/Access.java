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
  final org.springframework.transaction.support.TransactionTemplate transactions;
  final Owner owner;
  final Profiles profiles;
  final Mail mail;
  final EmailCodes codes;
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
  Object options(){return Map.of("mode",mode(),"email",mail.ready(),"full",profiles.full(),"codeSeconds",codes.lifetime(),"resendSeconds",EmailCodes.RESEND);}
  // Only invitation redemption can opt out. Other requests omit this JSON field.
  record Form(String email,String purpose,String code,String username,String password,String displayName,Boolean skipBinding){
    Form(String email,String purpose,String code,String username,String password){
      this(email,purpose,code,username,password,null,false);
    }
  }
  @PostMapping("/admin/username/{id}")
  @Transactional
  void rename(@PathVariable long id,@RequestBody Form f){
    String name=Objects.toString(f.username,"").strip().toLowerCase(Locale.ROOT);
    if(!name.matches("[a-z0-9][a-z0-9._-]{2,39}"))
      throw new IllegalArgumentException("Use 3–40 letters, digits, dots, underscores or dashes. Start with a letter or digit.");
    String before=db.queryForObject("select username from accounts where id=? and role<>'ADMIN' for update",String.class,id);
    if(before.equals(name))return;
    if(db.queryForObject("select count(*) from accounts where username=?",Integer.class,name)>0)
      throw new IllegalArgumentException("Username already taken.");
    db.update("update accounts set username=?,session_version=session_version+1 where id=?",name,id);
    db.update("insert into notifications(owner,message) values(?,?)",id,"Your administrator changed your username to "+name+".");
    moderation.log(id,"rename",before);
  }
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
    String key=purpose+"|"+email+Objects.toString(id,"");
    if(EmailCodes.shortCode(purpose))codes.reserve(purpose,email);
    else if(sent.asMap().putIfAbsent(key,true)!=null)
      throw new IllegalArgumentException("A code was recently requested. Wait two minutes before resending.");
    // Keep anonymous recovery and sign-up responses independent of mailbox membership.
    if(purpose.equals("reset")){
      Thread.startVirtualThread(()->{
        try{deliver(email,purpose,null);}catch(Exception failed){deliveryFailed(purpose,failed);}
      });
      return;
    }
    try{deliver(email,purpose,id);}
    catch(IllegalArgumentException invalid){throw invalid;}
    catch(Exception failed){
      deliveryFailed(purpose,failed);
      throw new IllegalArgumentException("We couldn’t send the email. Try again in two minutes or contact the administrator.");
    }
  }
  void deliveryFailed(String purpose,Exception failed){
    failures.incrementAndGet();
    org.slf4j.LoggerFactory.getLogger(Access.class).warn("Mail delivery failed for {} ({})",purpose,
      failed instanceof Gmail.ProviderError provider?provider.getMessage():failed.getClass().getSimpleName());
  }
  void deliver(String email,String purpose,Long account)throws Exception{
    if(purpose.equals("reset")){
      var users=db.queryForList("select id from accounts where verified_email=? and not banned",Long.class,email);
      if(users.isEmpty())return;
      account=users.getFirst();
    }else if(db.queryForObject("select count(*) from accounts where verified_email=?",Integer.class,email)>0){
      if(purpose.equals("register")){
        mail.send(email,"existing","");
        return;
      }
      throw new IllegalArgumentException("This Gmail address is already linked.");
    }
    if(EmailCodes.shortCode(purpose)){
      String code=codes.generate();
      String digest=encoder.encode(code);
      mail.send(email,purpose,code);
      codes.install(purpose,email,account,digest);
      return;
    }
    String token=UUID.randomUUID().toString().replace("-","");
    db.update("delete from access_tokens where expires<now() or (purpose=? and mailbox=? and account_id <=> ?)",purpose,email,account);
    db.update("insert into access_tokens values(?,?,?,?,timestampadd(minute,20,now()))",hash(token),purpose,account,email);
    try{mail.send(email,purpose,token);}
    catch(Exception error){
      db.update("delete from access_tokens where digest=?",hash(token));
      throw error;
    }
  }
  @PostMapping("/access/request")
  void request(@RequestBody Form f){
    limit();
    if(!"reset".equals(f.purpose)&&!("register".equals(f.purpose)&&mode().equals("public")))
      throw new IllegalArgumentException("Registration is closed.");
    if("register".equals(f.purpose))profiles.checkCapacity();
    issue(f.email,f.purpose,null);
  }
  @PostMapping("/admin/access")
  @Transactional
  void config(@RequestBody Form f){
    if("invite".equals(f.purpose)&&f.email!=null){
      if(!mode().equals("invite"))throw new IllegalArgumentException("Choose invitation mode first.");
      profiles.checkCapacity();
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
  void bind(@RequestBody Form f){
    limit();
    long id=owner.id();
    if(Objects.toString(f.code,"").isBlank()){
      password(id,f.password);
      issue(f.email,"bind",id);
      return;
    }
    transactions.executeWithoutResult(status->confirm(id,f));
  }
  void confirm(long id,Form f){
    password(id,f.password);
    var row=redeem(f.code);
    if((f.email!=null&&!address(f.email).equals(row.get("mailbox")))||!"bind".equals(row.get("purpose"))||!Objects.equals(row.get("account_id"),id))throw invalid();
    db.update("update accounts set verified_email=?,email_general=false,email_chapters='off',mail_topics=0,email_retry=null,email_notice_id=(select coalesce(max(id),0) from notifications where owner=accounts.id) where id=?",address((String)row.get("mailbox")),id);
    bumpDeliveryRevision(id);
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
  @Transactional(noRollbackFor=EmailCodes.Rejected.class)
  void complete(@RequestBody Form f){
    limit();
    codes.peer(false);
    // Allow already issued legacy links only while their original, stored digest is valid.
    boolean legacy=f.code!=null&&f.code.matches("[0-9a-f]{32}");
    var row=EmailCodes.shortCode(f.purpose)&&!legacy?
        codes.consume(f.purpose,address(f.email),f.code):redeem(f.code);
    String purpose=(String)row.get("purpose");
    if(!purpose.equals(f.purpose))throw invalid();
    String email=address((String)row.get("mailbox"));
    if(f.email!=null&&!address(f.email).equals(email))throw invalid();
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
      String display=Objects.toString(f.displayName,"").strip();
      if(display.length()>70)throw new IllegalArgumentException("Choose a shorter display name.");
      boolean bind=purpose.equals("register")||!Boolean.TRUE.equals(f.skipBinding);
      if(bind && db.queryForObject("select count(*) from accounts where verified_email=?",Integer.class,email)>0)
        throw new IllegalArgumentException("This Gmail address is already linked.");
      db.update("update accounts set joined_via=?,verified_email=?,display_name=? where username=?",state,bind?email:null,
          display.isBlank()?f.username.strip():display,f.username.strip().toLowerCase(Locale.ROOT));
      db.update("insert into notifications(owner,message) select id,'A new reader joined.' from accounts where role='ADMIN'");
    }
  }
  @GetMapping("/admin/gmail")
  Object connections(){
    return db.queryForList("select id,username,verified_email,email_retry,role,email_general+0 email_general,email_chapters from accounts order by username");
  }
  record Probe(boolean ok,String message,Instant at){}
  private volatile Probe authCheck,sendCheck;
  private String adminInbox(){
    return db.queryForObject("select verified_email from accounts where id=? and role='ADMIN' and not banned",String.class,owner.id());
  }
  record MailHealth(boolean configured,boolean linked,long errors,Probe connection,Probe delivery,String sender){}
  @GetMapping("/admin/gmail/health")
  MailHealth mailHealth(){
    return new MailHealth(mail.ready(),adminInbox()!=null,mailErrors(),authCheck,sendCheck,mail.sender());
  }
  @PostMapping("/admin/gmail/check")
  Probe checkGmail(){return diagnose(false);}
  @PostMapping("/admin/gmail/test")
  Probe testGmail(){return diagnose(true);}
  private Probe diagnose(boolean send){
    String inbox=adminInbox();
    if(!mail.ready())throw new IllegalArgumentException("Check the Gmail sender configuration.");
    if(send && inbox==null)throw new IllegalArgumentException("Link your own Gmail address in Settings first.");
    String key=send?"admin:test":"admin:check";
    if(sent.asMap().putIfAbsent(key,true)!=null)
      throw new IllegalArgumentException("Please wait two minutes between checks of the same type.");
    Probe result;
    try{
      if(send)mail.send(inbox,"diagnostic","");
      else mail.checkConnection();
      result=new Probe(true,send?"Gmail accepted the message. Check your inbox and spam folder.":"Google accepted the sender credentials.",Instant.now());
    }catch(Exception ex){
      if(ex instanceof InterruptedException) Thread.currentThread().interrupt();
      deliveryFailed(key,ex);
      String message=ex instanceof Gmail.ProviderError provider?
        provider.getMessage()+(provider.getMessage().startsWith("OAuth")?
          " · Check the OAuth grant and client credentials.":" · Check Gmail API access and sending limits."):
        "No confirmation from Google. Check connectivity before retrying.";
      result=new Probe(false,message,Instant.now());
    }
    if(send)sendCheck=result;else authCheck=result;
    return result;
  }
  @PostMapping("/account/email/unlink")
  @Transactional
  void unlinkSelf(@RequestBody Form f){
    limit();
    long id=owner.id();
    password(id,f.password);
    unlink(id,f.email);
  }
  @PostMapping("/admin/gmail/{id}/unlink")
  @Transactional
  void unlinkReader(@PathVariable long id,@RequestBody Form f){
    limit();
    password(owner.id(),f.password);
    var names=db.queryForList("select username from accounts where id=? and role<>'ADMIN' for update",String.class,id);
    if(names.isEmpty())throw new IllegalArgumentException("Use Settings for your own Gmail.");
    unlink(id,f.email);
    moderation.log(id,"unlink Gmail",names.getFirst());
  }
  private void unlink(long id,String email){
    if(db.update("update accounts set verified_email=null,email_general=false,email_chapters='off',mail_topics=0,email_retry=null,email_notice_id=(select coalesce(max(id),0) from notifications where owner=accounts.id) where id=? and verified_email=?",id,address(email))!=1)
      throw new IllegalArgumentException("The address changed. Refresh and try again.");
    bumpDeliveryRevision(id);
    db.update("delete from access_tokens where account_id=?",id);
    db.update("insert into notifications(owner,message) values(?,'Gmail disconnected. Email updates and password recovery are off until you verify a new address.')",id);
  }
  private void bumpDeliveryRevision(long id){
    db.update("insert ignore into lily_preferences(owner) values(?)",id);
    db.update("update lily_preferences set alert_revision=alert_revision+1 where owner=?",id);
  }
  record Delivery(boolean general,String chapters,Long expectedRevision){}
  @PostMapping("/account/delivery")
  @Transactional
  void delivery(@RequestBody Delivery f){
    if(f.chapters==null||!Set.of("off","library","favorites","tracked").contains(f.chapters))
      throw new IllegalArgumentException("Choose a chapter list.");
    if(!mail.ready() && (f.general||!f.chapters.equals("off")))
      throw new IllegalArgumentException("Email unavailable. Disable both options together.");
    long id=owner.id();
    db.queryForObject("select id from accounts where id=? for update",Long.class,id);
    if(f.expectedRevision!=null && !f.expectedRevision.equals(db.queryForObject(
        "select coalesce(max(alert_revision),0) from lily_preferences where owner=?",Long.class,id)))
      throw new IllegalArgumentException("Delivery settings changed. Refresh and try again.");
    if(Set.of("library","favorites").contains(f.chapters) &&
        db.queryForObject("select count(*) from lily_preferences where owner=? and shared_lists",Integer.class,id)>0)
      throw new IllegalArgumentException("Refresh Settings and choose the shared lists.");
    if(f.general && !db.queryForObject("select email_general from accounts where id=?",Boolean.class,id))
      db.update("update notifications set mail_ok=false where owner=? and topic=0",id);
    if(db.update("""
        update accounts set
          email_notice_id=if(email_general=? or mail_topics<>0,email_notice_id,(select coalesce(max(id),0) from notifications where owner=?)),
          email_release_id=if(email_chapters=?,email_release_id,(select coalesce(max(id),0) from lily_inbox where owner=?)),
          email_general=?,email_chapters=?,email_retry=null
        where id=? and verified_email is not null and not banned
        """,f.general,id,f.chapters,id,f.general,f.chapters,id)!=1)
      throw new IllegalArgumentException("Verify a Gmail address first.");
    bumpDeliveryRevision(id);
  }
  @PostMapping("/account/delete")
  @Transactional
  void remove(@RequestBody Form f){
    limit();long id=owner.id();password(id,f.password);
    if(db.queryForObject("select count(*) from accounts where id=? and username=? and role<>'ADMIN'",Integer.class,id,f.username)!=1)
      throw new IllegalArgumentException("Verify your username. The administrator account is protected.");
    if(db.update("""
        insert into account_departures(username,joined_via,joined_on)
        select username,joined_via,joined_on from accounts where id=? and username=? and role<>'ADMIN' for update
        """,id,f.username)!=1)throw invalid();
    Long departure=db.queryForObject("select last_insert_id()",Long.class);
    moderation.purge(id);
    db.update("insert into notifications(owner,message,departure_id) select id,'A reader deleted their account.',? from accounts where role='ADMIN'",departure);
  }
}
