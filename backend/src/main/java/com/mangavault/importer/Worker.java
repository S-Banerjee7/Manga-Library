package com.mangavault.importer;

import static com.mangavault.importer.Parser.*;

import com.mangavault.library.Library;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@RequiredArgsConstructor
class Worker {
  final JdbcTemplate db;
  final com.mangavault.common.WorkWindow window;
  final TransactionTemplate tx;
  final Library library;

  @Scheduled(fixedDelay = 300)
  void tick() {
    if (window.idle()) return;
    tx.executeWithoutResult(
        status -> {
          var jobs =
              db.queryForList(
                  "select * from jobs where state in ('running','reversing') order by id limit 1"
                      + " for update skip locked");
          if (jobs.isEmpty()) return;
          window.active();
          var j = jobs.getFirst();
          long job = (long) j.get("id"), owner = (long) j.get("owner");
          if (j.get("state").equals("reversing")) {
            reverse(job, owner);
            return;
          }
          var rows =
              db.queryForList(
                  "select * from items where job=? and result='pending' order by id limit 100",
                  job);
          int applied = 0, skipped = 0, failed = 0;
          for (var r : rows) {
            String title = (String) r.get("title"),
                label = (String) r.get("chapter"),
                policy = (String) r.get("decision");
            String result = "skipped", old = null;
            Long target = null, revision = null;
            if (!policy.equals("omit")) {
              var existing =
                  db.queryForList(
                      "select id,chapter,revision,status from entries where owner=? and title_key=? for"
                          + " update",
                      owner,
                      key(title));
              if (existing.isEmpty()) {
                target = library.create(owner, new Library.Add(title, label, null,null,Boolean.TRUE.equals(j.get("credit_today")) || "1".equals(String.valueOf(j.get("credit_today")))), "Import");
                revision = db.queryForObject("select revision from entries where id=?",Long.class,target);
                result = "applied";
              } else {
                var e = existing.getFirst();
                old = (String) e.get("chapter");
                target = (Long) e.get("id");
                boolean higher = policy.equals("higher") && !label.equals(old);
                if ("Dropped".equals(e.get("status"))) result="skipped";
                else if (policy.equals("ask")
                    || higher
                        && !old.isBlank()
                        && (number(old) == null
                            || number(label) == null
                            || number(label).compareTo(number(old)) == 0)) result = "failed";
                else if (!old.equals(label)
                    && (policy.equals("replace")
                        || higher && (old.isBlank() || number(label).compareTo(number(old)) > 0))) {
                  library.change(target, old, label, "import");
                  revision = (long) e.get("revision") + 1;
                  result = "applied";
                }
              }
            }
            db.update(
                "update items set result=?,entry_id=?,prior_label=?,after_revision=? where id=?",
                result,
                target,
                old,
                revision,
                r.get("id"));
            switch (result) {
              case "applied" -> applied++;
              case "failed" -> failed++;
              default -> skipped++;
            }
          }
          db.update(
              "update jobs set"
                  + " state=if(processed+?=total,'done','running'),processed=processed+?,applied=applied+?,skipped=skipped+?,failed=failed+?"
                  + " where id=?",
              rows.size(),
              rows.size(),
              applied,
              skipped,
              failed,
              job);
        });
  }

  void reverse(long job, long owner) {
    var rows =
        db.queryForList(
            "select * from items where job=? and result='applied' order by id desc limit 100", job);
    int kept = 0;
    for (var r : rows) {
      long id = (long) r.get("entry_id");
      var current =
          db.queryForList(
              "select revision from entries where owner=? and id=? for update",
              Long.class,
              owner,
              id);
      // A preceding reversal in this same chunk can advance the expected revision.
      Long expected =
          db.queryForObject(
              "select coalesce(expected_revision,after_revision) from items where id=?",
              Long.class,
              r.get("id"));
      boolean protect = current.isEmpty() || !current.getFirst().equals(expected);
      if (protect) kept++;
      else if (r.get("prior_label") == null) db.update("delete from entries where id=?", id);
      else {
        library.change(id, (String) r.get("chapter"), (String) r.get("prior_label"), "rollback");
        // Earlier changes by the same job can still be reversed, never intervening edits.
        db.update(
            "update items set expected_revision=? where job=? and entry_id=? and after_revision=?"
                + " and result='applied'",
            current.getFirst() + 1,
            job,
            id,
            (long) r.get("after_revision") - 1);
      }
      db.update(
          "update items set result=? where id=?", protect ? "preserved" : "reversed", r.get("id"));
    }
    db.update(
        "update jobs set preserved=preserved+?,state=? where id=?",
        kept,
        rows.size() < 100 ? "reversed" : "reversing",
        job);
  }
}
