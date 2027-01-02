package com.mangavault.auth;

import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import com.github.benmanes.caffeine.cache.*;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
class EmailCodes {
  static final String ALPHABET="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  static final int RESEND=60, MAX_FAILURES=5;
  private final SecureRandom random=new SecureRandom();
  final Environment env;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final TransactionTemplate transactions;
  final Cache<String,AtomicInteger> peers=Caffeine.newBuilder().maximumSize(2048)
      .expireAfterWrite(java.time.Duration.ofMinutes(10)).build();

  static int lifetime(Environment env){
    return Math.clamp(env.getProperty("GLYPHARYN_CODE_SECONDS",Integer.class,300),60,900);
  }
  int lifetime(){return lifetime(env);}
  String generate(){
    var out=new StringBuilder();
    for(int i=0;i<8;i++)out.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
    return out.toString();
  }
  static boolean shortCode(String purpose){return "register".equals(purpose)||"reset".equals(purpose);}
  static String bucket(String purpose,String email){return Access.hash(purpose+"|"+email);}
  void peer(boolean send){
    var attrs=org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
    if(attrs instanceof org.springframework.web.context.request.ServletRequestAttributes request){
      String address=request.getRequest().getRemoteAddr();
      if(peers.get(send+"|"+address,k->new AtomicInteger()).incrementAndGet()>(send?15:40))
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS);
    }
  }
  void reserve(String purpose,String email){
    peer(true);
    String hash=bucket(purpose,email);
    transactions.executeWithoutResult(tx->{
      db.update("delete from code_limits where issued<timestampadd(day,-1,utc_timestamp()) limit 50");
      db.update("insert ignore into code_limits(bucket,started,issued,requests) values(?,utc_timestamp(),timestampadd(hour,-2,utc_timestamp()),0)",hash);
      if(db.update("""
          update code_limits set requests=if(started<=timestampadd(hour,-1,utc_timestamp()),1,requests+1),
          started=if(started<=timestampadd(hour,-1,utc_timestamp()),utc_timestamp(),started),issued=utc_timestamp()
          where bucket=? and issued<=timestampadd(second,?,utc_timestamp())
          and (requests<6 or started<=timestampadd(hour,-1,utc_timestamp()))
          """,hash,-RESEND)!=1)throw new IllegalArgumentException("Please wait before requesting another code.");
    });
  }
  void install(String purpose,String email,Long account,String digest){
    transactions.executeWithoutResult(tx->{
      db.update("update code_limits set failures=0 where bucket=?",bucket(purpose,email));
      db.update("delete from access_tokens where expires<=now() or (purpose=? and mailbox=?)",purpose,email);
      db.update("insert into access_tokens values(?,?,?,?,timestampadd(second,?,now()))",digest,purpose,account,email,lifetime());
    });
  }
  static final class Rejected extends IllegalArgumentException {
    Rejected(){super("Invalid or expired code. Check your email or request another code.");}
  }
  // Called within the account transaction. A bad guess alone must commit its counter.
  Map<String,Object> consume(String purpose,String email,String raw){
    String key=bucket(purpose,email);
    var counters=db.queryForList("select failures from code_limits where bucket=? for update",Integer.class,key);
    if(counters.isEmpty()||counters.getFirst()>=MAX_FAILURES)throw new Rejected();
    var rows=db.queryForList("select * from access_tokens where mailbox=? and purpose=? and expires>now() for update",email,purpose);
    if(rows.size()!=1)throw new Rejected();
    var row=rows.getFirst();
    String digest=row.get("digest").toString().strip();
    String code=Objects.toString(raw,"").strip().toUpperCase(Locale.ROOT);
    if(!code.matches("["+ALPHABET+"]{8}")||!digest.startsWith("$2")||!encoder.matches(code,digest)){
      db.update("update code_limits set failures=failures+1 where bucket=?",key);
      if(counters.getFirst()+1>=MAX_FAILURES)db.update("delete from access_tokens where digest=?",digest);
      throw new Rejected();
    }
    if(db.update("delete from access_tokens where digest=? and expires>now()",digest)!=1)throw new Rejected();
    return row;
  }
}
