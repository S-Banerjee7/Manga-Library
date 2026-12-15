package com.mangavault.backup;

import com.mangavault.auth.Owner;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class BackupApi {
  final Owner owner;
  final Portability service;

  @GetMapping("/api/export/{format}")
  ResponseEntity<String> export(@PathVariable String format) throws java.io.IOException {
    return ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=mangavault." + format)
        .header("Content-Type", "application/octet-stream")
        .body(service.export(owner.id(), format));
  }

  @PostMapping("/api/enrich")
  int enrich(@RequestBody Portability.Backup backup) {
    return service.enrich(owner.id(), backup);
  }

  @PostMapping("/api/restore")
  int restore(@RequestBody Portability.Backup backup) {
    return service.restore(owner.id(), backup);
  }
}
