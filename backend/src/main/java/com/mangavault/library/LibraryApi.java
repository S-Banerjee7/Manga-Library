package com.mangavault.library;

import static com.mangavault.library.Library.*;

import com.mangavault.auth.Owner;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
class LibraryApi {
  private final Library service;
  private final Owner owner;
  private final Reading reading;

  @ExceptionHandler(ReadingSequence.Ambiguous.class)
  @ResponseStatus(org.springframework.http.HttpStatus.CONFLICT)
  Map<String,Object> remaining(ReadingSequence.Ambiguous ambiguous) {
    return Map.of("message",ambiguous.getMessage(),"code","remaining_credit","reports",ambiguous.reports(),
        "fixed",ambiguous.fixed(),"total",ambiguous.total(),"daily",ambiguous.daily(),"lifetime",ambiguous.lifetime());
  }

  @GetMapping("/reading")
  Object lifetime() { return reading.lifetime(owner.id()); }

  @GetMapping("/reading/{id}")
  Object passes(@PathVariable long id) { return reading.passes(owner.id(),id); }

  @PostMapping("/reading/{id}")
  void changePass(@PathVariable long id,@RequestBody Reading.Command change) {
    reading.apply(owner.id(),id,change,"Website");
  }

  @GetMapping("/library")
  Page list(@RequestParam Map<String, String> f) {
    return service.list(owner.id(), f);
  }

  @PostMapping("/library")
  long add(@RequestBody Add a) {
    return service.create(owner.id(), a, "Website");
  }

  @GetMapping("/library/{id}")
  Object one(@PathVariable long id) {
    return service.one(owner.id(), id);
  }

  @PutMapping("/library/{id}")
  void edit(@PathVariable long id, @RequestBody Edit a,
      @RequestParam(defaultValue="false") boolean confirmed) {
    service.edit(owner.id(), id, a, confirmed, false);
  }

  @PutMapping("/library/{id}/quick")
  Object quick(@PathVariable long id,@RequestBody Quick change) {
    return service.quick(owner.id(),id,change,"Website");
  }

  @DeleteMapping("/library/{id}")
  void remove(@PathVariable long id, @RequestParam long revision) {
    service.remove(owner.id(), id, revision);
  }

  @PostMapping("/progress")
  void steps(@RequestBody List<Step> steps) {
    service.bulk(owner.id(), steps);
  }

  @GetMapping("/history")
  Object history(@RequestParam(required = false) Long id) {
    var rows=service.visibleHistory(owner.id(), id);
    // Evidence belongs to recovery and undo. The reader needs only the basis and amounts here.
    rows.forEach(ReadingSequence::describeCredit);
    return rows;
  }

  @GetMapping("/history/{id}/evidence")
  Object checkReport(@PathVariable long id){return service.checkReport(owner.id(),id);}

  @GetMapping("/history/preferences")
  HistoryView historyView(){return service.historyView(owner.id());}

  @PutMapping("/history/preferences")
  void chooseHistory(@RequestBody HistoryChoice choice){
    service.setHistoryView(owner.id(),choice,false);
  }

  @PutMapping("/admin/history/default")
  void defaultHistory(@RequestBody HistoryChoice choice){
    service.setHistoryView(owner.id(),choice,true);
  }

  @GetMapping("/library/{id}/chapters")
  Object chapters(@PathVariable long id) {
    return service.chapters(owner.id(), id);
  }

  @PutMapping("/library/{id}/chapters")
  void save(
      @PathVariable long id, @RequestParam(required = false) Long key, @RequestBody Chapter c) {
    service.chapter(owner.id(), id, key, c);
  }

  @DeleteMapping("/library/{id}/chapters")
  void delete(@PathVariable long id, @RequestParam long key) {
    service.chapter(owner.id(), id, key, null);
  }

  @GetMapping("/updates")
  Object updates() {
    return service.updates(owner.id());
  }

  @PutMapping("/ratings")
  void rate(@RequestBody Ratings request) {
    service.rate(owner.id(), request);
  }

  @GetMapping("/analytics")
  Object stats() {
    return service.stats(owner.id());
  }
}
