package com.mangavault.backup;

import com.mangavault.auth.Owner;
import java.util.*;
import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/restoration")
class RestoreJobs {
  final Portability service;
  final Owner owner;
  private final Map<Long, State> states = new ConcurrentHashMap<>();
  record State(String id, String stage, int percent, int added, String message) {}

  @GetMapping
  State status() {
    return states.getOrDefault(owner.id(), new State("", "idle", 0, 0, ""));
  }

  @PostMapping
  synchronized State start(@RequestParam String mode, @RequestParam(defaultValue="") String confirm,
      @RequestBody Portability.Backup backup) {
    if (mode.equals("replace") && !confirm.equals("REPLACE"))
      throw new IllegalArgumentException("Confirm replacement first.");
    if (states.values().stream().anyMatch(s -> s.stage.equals("running")))
      throw new IllegalArgumentException("A restore is already running.");
    long account = owner.id();
    String id = UUID.randomUUID().toString();
    var initial = new State(id, "running", 0, 0, "");
    states.put(account, initial);
    Thread.startVirtualThread(() -> {
      try {
        int count = service.restoreMode(account, backup, mode, percent -> {
          if (states.get(account).percent != percent)
            states.put(account, new State(id, "running", percent, 0, ""));
        });
        int skipped = backup.entries().size() - count;
        states.put(account, new State(id, "done", 100, count,
            count + (count == 1 ? " title restored · " : " titles restored · ") + skipped + (skipped == 1 ? " duplicate skipped" : " duplicates skipped")));
      } catch (RuntimeException ex) {
        String reason = ex instanceof IllegalArgumentException ? ex.getMessage() :
            "Check the backup format and database connection.";
        states.put(account, new State(id, "failed", 0, 0, "Restore failed. " + reason));
      }
    });
    return initial;
  }
}
