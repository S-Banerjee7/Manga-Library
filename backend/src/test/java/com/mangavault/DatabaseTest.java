package com.mangavault;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.mangavault.importer.Imports;
import com.mangavault.library.Library;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest(properties = {"vault.metadata=false", "vault.password=integration-test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class DatabaseTest {
  @Container static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

  @DynamicPropertySource
  static void db(DynamicPropertyRegistry r) {
    r.add("spring.datasource.url", mysql::getJdbcUrl);
    r.add("spring.datasource.username", mysql::getUsername);
    r.add("spring.datasource.password", mysql::getPassword);
  }

  @Autowired MockMvc mvc;
  @Autowired Library library;
  @Autowired Imports imports;
  @Autowired JdbcTemplate jdbc;

  @Autowired com.mangavault.metadata.Catalogue catalogue;

  @Test
  void mergeProviderRecordsWithoutLosingMarks() {
    long owner = jdbc.queryForObject("select id from accounts where username='admin'", Long.class);
    var positive =
        new com.mangavault.metadata.MetadataProvider.Comic(
            1234,
            "Orchid",
            "",
            "manhwa",
            "Action",
            "Maps",
            "",
            "",
            "Synopsis",
            "",
            "",
            null,
            null,
            null,
            null,
            "abc");
    long negative = -Long.parseLong("abc", 36);
    jdbc.update(
        "insert into catalogue(id,title,format,mu_id) values(?, 'Orchid','manhwa','abc')",
        negative);
    jdbc.update("insert into catalogue(id,title,format) values(1234,'Orchid','manhwa')");
    jdbc.update(
        "insert into reader_marks(owner,manga,bookmark,favorite)"
            + " values(?,?,true,false),(?,1234,false,true)",
        owner,
        negative,
        owner);
    catalogue.storeForDiscovery(positive);
    assertEquals(1234L, catalogue.canonical(negative));
    assertEquals(
        1L,
        jdbc.queryForObject(
            "select count(*) from reader_marks where owner=? and manga=1234 and bookmark and"
                + " favorite",
            Long.class,
            owner));
    assertEquals(
        0L, jdbc.queryForObject("select count(*) from catalogue where id=?", Long.class, negative));
  }

  @Test
  void protectedRoutes() throws Exception {
    mvc.perform(get("/api/library")).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/library")).andExpect(status().isForbidden());
  }

  @Test
  void revisionAndRollback() throws Exception {
    long owner = jdbc.queryForObject("select id from accounts where username='admin'", Long.class);
    var rows = imports.preview(owner, new Imports.Input("Solo leveling 121\n86 12", "txt"));
    long job = imports.start(owner, new Imports.Batch(rows, "keep"));
    await(job, "done");
    long id = jdbc.queryForObject("select id from entries where title='Solo leveling'", Long.class);
    var step = new Library.Step(id, 0, "add", null, 1);
    library.move(owner, step);
    assertThrows(IllegalStateException.class, () -> library.move(owner, step));
    imports.control(owner, job, "rollback");
    await(job, "reversed");
    assertEquals("122", library.one(owner, id).get("chapter"));
    assertEquals(1, library.list(owner, Map.of()).total());
  }

  void await(long id, String state) throws Exception {
    for (int i = 0; i < 100; i++) {
      if (state.equals(jdbc.queryForObject("select state from jobs where id=?", String.class, id)))
        return;
      Thread.sleep(100);
    }
    fail("Timed out waiting for " + state);
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void publishedRangeIgnoresReadingProgress() {
    long owner = jdbc.queryForObject("select id from accounts where username='admin'", Long.class);
    for (String label : List.of("20", "45a", "48-50", "51", "unknown")) {
      long id = library.add(owner, new Library.Add("RangeCase " + label, "99", null));
      jdbc.update("update entries set feed_override=? where id=?", "local:" + id, id);
      if (!label.equals("unknown"))
        jdbc.update("insert into release_feeds(feed_key,latest,listed_label,ordered_parts) values(?,?,?,true)",
            "local:" + id, label, label.equals("48-50") ? "50" : label);
    }
    assertEquals(1, library.list(owner, Map.of("name","RangeCase","maxPublished","20")).total());
    assertEquals(2, library.list(owner, Map.of("name","RangeCase","minPublished","50")).total());
    var range = library.list(owner, Map.of("name","RangeCase","minPublished","45",
        "maxPublished","50","sort","Published chapters","size","1"));
    assertEquals(2, range.total());
    assertEquals("50", range.rows().getFirst().get("latest"));
    assertThrows(IllegalArgumentException.class, () ->
        library.list(owner, Map.of("minPublished","50","maxPublished","45")));
  }
}
