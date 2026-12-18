package com.mangavault.recovery;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;

/** Temporary V12 build. The unique origin also guards against repetition on free-tier wakes. */
@Component
@RequiredArgsConstructor
class BeforeUpgrade {
  final RecoveryService service;
  final JdbcTemplate db;
  static final String ORIGIN="Manual pre-V13";
  @EventListener(ApplicationReadyEvent.class)
  void capture(){
    if(!service.configured())return;
    Thread.startVirtualThread(()->{
      try {
        if(!"12".equals(db.queryForObject("select version from flyway_schema_history where success=1 order by installed_rank desc limit 1",String.class)))return;
        var ledger=service.ledger();
        if(ledger.history.stream().anyMatch(p->ORIGIN.equals(p.origin)))return;
        if(ledger.available().size()>=BackupLedger.KEEP){
          System.out.println("RecoveryCheck rotation blocked");return;
        }
        long actor=db.queryForObject("select id from accounts where role='ADMIN' and not banned order by id limit 1",Long.class);
        System.out.println("RecoveryCheck starting V12");
        if(!service.start(actor,ORIGIN,result->System.out.println("RecoveryCheck "+result)))
          System.out.println("RecoveryCheck unavailable");
      } catch(Exception failure){
        System.out.println("RecoveryCheck storage or schema precheck failed");
      }
    });
  }
}
