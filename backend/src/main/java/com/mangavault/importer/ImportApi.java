package com.mangavault.importer;

import com.mangavault.auth.Owner;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/imports")
class ImportApi {
  final Owner owner;
  final Imports service;

  @PostMapping("/preview")
  Object preview(@RequestBody Imports.Input input) {
    return service.preview(owner.id(), input);
  }

  @PostMapping
  long confirm(@RequestBody Imports.Batch batch) {
    return service.start(owner.id(), batch);
  }

  @GetMapping
  Object jobs() {
    return service.jobs(owner.id());
  }

  @GetMapping("/{id}")
  Object details(@PathVariable long id) {
    return service.details(owner.id(), id);
  }

  @PostMapping("/{id}/{action}")
  void control(@PathVariable long id, @PathVariable String action) {
    service.control(owner.id(), id, action);
  }
}
