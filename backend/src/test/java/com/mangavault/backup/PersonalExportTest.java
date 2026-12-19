package com.mangavault.backup;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.apache.commons.csv.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class PersonalExportTest {
  @Test void personalNamesAndSourceLinksStaySeparate() throws Exception {
    List<Map<String,Object>> rows = List.of(
        Map.of("title", "Zebra", "chapter", "22.2", "manga", 123, "source_title", "Alternate, title",
               "source_url", "https://example.org/title/123", "status", "Unclassified",
               "sync_state", "matched", "source_publication", "hiatus"),
        Map.of("title", "apple", "chapter", "0", "source_title", "=unsafe"),
        Map.of("title", "Blank"));
    var exports = new Portability(new JdbcTemplate() {
      @Override public List<Map<String,Object>> queryForList(String sql, Object... args) {
        return rows;
      }
    }, null, null, null, null);
    assertEquals("apple 0\nBlank\nZebra 22.2\n", exports.export(1, "txt"));
    try (var csv = CSVParser.parse(exports.export(1, "csv"),
        CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get())) {
      var data = csv.getRecords();
      assertEquals(3, data.size());
      assertEquals("Zebra", data.getFirst().get(0));
      assertEquals("22.2", data.getFirst().get(1));
      assertEquals("Alternate, title", data.getFirst().get("source_title"));
      assertEquals("https://example.org/title/123", data.getFirst().get("source_url"));
      assertEquals("hiatus", data.getFirst().get("source_publication"));
      assertEquals("Unclassified", data.getFirst().get("status"));
      assertEquals("'=unsafe", data.get(1).get("source_title"));
    }
  }
}
