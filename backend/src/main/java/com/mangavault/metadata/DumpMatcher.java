package com.mangavault.metadata;

import com.mangavault.auth.Owner;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

/**
 * Streams an administrator-provided, extracted MangaBaka v1 JSONL dump. No upload or arbitrary
 * path.
 */
@Service
@RequiredArgsConstructor
class DumpMatcher {
  final ObjectMapper mapper;
  final Catalogue catalogue;
  final JdbcTemplate db;
  final JobOperator operator;
  final JobRepository repository;
  final TransactionTemplate tx;

  @Value("${MANGABAKA_JSONL:/data/series.jsonl}")
  String path;

  final AtomicBoolean busy = new AtomicBoolean();
  volatile String state = "ready";
  volatile int scanned, matched;

  boolean available() {
    return Files.isRegularFile(Path.of(path), LinkOption.NOFOLLOW_LINKS);
  }

  void start(long owner) {
    if (!available()) throw new IllegalArgumentException("Mount the extracted JSONL file first");
    if (!busy.compareAndSet(false, true)) throw new IllegalStateException();
    scanned = matched = 0;
    state = "scanning";
    Thread.startVirtualThread(
        () -> {
          try {
            var step =
                new StepBuilder("matchCatalogue", repository)
                    .tasklet(
                        (contribution, context) -> {
                          scan(owner);
                          return RepeatStatus.FINISHED;
                        })
                    .build();
            var job = new JobBuilder("catalogue", repository).start(step).build();
            var execution =
                operator.start(
                    job,
                    new JobParametersBuilder()
                        .addString("run", UUID.randomUUID().toString())
                        .toJobParameters());
            state = execution.getStatus().name().toLowerCase(Locale.ROOT);
          } catch (Exception e) {
            state = "failed";
          } finally {
            busy.set(false);
          }
        });
  }

  // Ignore differences in punctuation and spacing. Do not silently merge homonyms.
  static String normalized(String title) {
    return com.mangavault.importer.Parser.fuzzy(title).replaceAll("(?U)\\s+", "");
  }

  void scan(long owner) throws Exception {
    Map<String, Long> wanted = new HashMap<>();
    db.query(
        "select id,title_key from entries where owner=? and manga is null",
        r -> {
          wanted.put(r.getString(2), r.getLong(1));
        },
        owner);
    if (wanted.isEmpty()) return;
    Map<String, MetadataProvider.Comic> candidates = new HashMap<>();
    Set<String> ambiguous = new HashSet<>();
    Map<String, Set<String>> names = new HashMap<>();
    for (String title : wanted.keySet())
      names.computeIfAbsent(normalized(title), key -> new HashSet<>()).add(title);
    try (var reader = Files.newBufferedReader(Path.of(path))) {
      for (String line; (line = reader.readLine()) != null; ) {
        if (line.isBlank()) continue;
        var node = mapper.readTree(line);
        scanned++;
        if (!node.has("title") || !node.has("id"))
          throw new IllegalArgumentException("Expected v1 series objects");
        if (!MangaBaka.valid(node) || "novel".equals(node.path("type").asString(""))) continue;
        Set<String> hits = new HashSet<>();
        hits.addAll(names.getOrDefault(normalized(node.path("title").asString("")), Set.of()));
        for (var alias : node.path("titles")) {
          String value = normalized(alias.path("title").asString(""));
          if (!value.isBlank()) hits.addAll(names.getOrDefault(value, Set.of()));
        }
        if (hits.size() > 1) ambiguous.addAll(hits);
        for (String name : hits) {
          var comic = MangaBaka.comic(node);
          var other = candidates.putIfAbsent(name, comic);
          if (other != null && other.id() != comic.id()) ambiguous.add(name);
        }
      }
    }
    for (var pair : candidates.entrySet()) {
      String name = pair.getKey();
      var c = pair.getValue();
      if (ambiguous.contains(name)) continue;
      try {
        tx.executeWithoutResult(
            s -> {
              catalogue.save(c);
              matched +=
                  db.update(
                      "update entries set manga=?,sync_state='matched',attempts=0 where id=? and"
                          + " owner=? and title_key=? and manga is null",
                      c.id(),
                      wanted.get(name),
                      owner,
                      name);
              com.mangavault.library.Library.adoptFavorite(db, wanted.get(name));
            });
      } catch (org.springframework.dao.DuplicateKeyException ignored) {
        /* Another entry already has this identity. */
      }
    }
  }
}

@RestController
@RequiredArgsConstructor
class DumpApi {
  final DumpMatcher dump;
  final Owner owner;

  @GetMapping("/api/catalogue/dump")
  Object status() {
    return Map.of(
        "available",
        dump.available(),
        "state",
        dump.state,
        "scanned",
        dump.scanned,
        "matched",
        dump.matched);
  }

  @PostMapping("/api/catalogue/dump")
  void start() {
    dump.start(owner.id());
  }
}
