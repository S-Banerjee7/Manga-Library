package com.mangavault;

import static org.junit.jupiter.api.Assertions.*;

import com.mangavault.importer.Parser;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ParserTest {
  @Test
  void articleBeforeLabel() {
    var line = Parser.parse("Beyond the Prologue 20");
    assertEquals("Beyond the Prologue", line.title());
    assertEquals("20", line.chapter());
    assertTrue(line.review());
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "Solo leveling 121|Solo leveling|121",
        "86 12|86|12",
        "20th Century Boys 100|20th Century Boys|100",
        "Solo Leveling 121.5|Solo Leveling|121.5",
        "Solo Leveling Chapter 121|Solo Leveling|121",
        "Solo Leveling Ch 121|Solo Leveling|121",
        "Solo Leveling - 121|Solo Leveling|121",
        "Solo Leveling: 121|Solo Leveling|121",
        "東京 120.10|東京|120.10",
        "Tower Side Story 1|Tower|Side Story 1",
        "Manga 4-9|Manga|4-9",
        "Manga Epilogue|Manga|Epilogue"
      })
  void parse(String raw, String title, String chapter) {
    var line = Parser.parse(raw);
    assertEquals(title, line.title());
    assertEquals(chapter, line.chapter());
    assertFalse(line.review());
    assertEquals(raw, line.raw());
  }

  @Test
  void protectAmbiguous() {
    for (String raw : new String[] {"Solo", "86", "Example Part 2", "Title -1", "Title 1 2 3"})
      assertTrue(Parser.parse(raw).review(), raw);
  }

  @Test
  void normalize() {
    assertEquals(Parser.key(" ＳＯＬＯ  LEVELING "), Parser.key("Solo leveling"));
    assertNotEquals(Parser.key("A!"), Parser.key("A"));
  }

  @Test
  void distinctLabels() {
    assertNotEquals(Parser.parse("X 120.1").chapter(), Parser.parse("X 120.10").chapter());
  }
}
