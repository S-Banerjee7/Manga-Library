package com.mangavault.importer;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

public final class Parser {
  private Parser() {}

  public record Line(String raw, String title, String chapter, boolean review) {}

  static final String NUMBER = "[0-9]{1,18}(?:\\.[0-9]{1,12})?";
  static final Pattern ENTRY =
      Pattern.compile(
          "^(.+?)(?:\\s+(?:chapter|ch\\.?)\\s*[:#-]?\\s*|\\s*:\\s*|\\s+[-–—]\\s+|\\s+)("
              + NUMBER
              + "(?:\\s*[-–]\\s*"
              + NUMBER
              + ")?|(?:prologue|epilogue|side story|bonus|special)(?:\\s+"
              + NUMBER
              + ")?)$",
          Pattern.CASE_INSENSITIVE);

  public static String clean(String s) {
    return Normalizer.normalize(Objects.toString(s, ""), Normalizer.Form.NFC)
        .replaceAll("(?U)\\s+", " ")
        .strip();
  }

  public static String key(String s) {
    return Normalizer.normalize(clean(s), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
  }

  public static String fuzzy(String s) {
    return key(s).replaceAll("[\\p{P}\\s]+", "");
  }

  public static BigDecimal number(String label) {
    return label != null && label.matches(NUMBER) ? new BigDecimal(label) : null;
  }

  public static Line parse(String raw) {
    String line = clean(raw.replace("\uFEFF", ""));
    Matcher m = ENTRY.matcher(line);
    if (!m.matches()) return new Line(raw, line, "", true);
    String title = m.group(1).trim(), ch = m.group(2);
    // A special-label word after an article can be the last word of the series title.
    if (title.matches("(?i).+ (?:the|a|an)")
        && ch.matches("(?i)(?:prologue|epilogue|bonus|special|side story) " + NUMBER)) {
      int split = line.lastIndexOf(' ');
      return new Line(raw, line.substring(0, split), line.substring(split + 1), true);
    }
    boolean unclear =
        title.matches("(?i).*(?:vol\\.?|volume|part|season|book|arc|#|[-:])$")
            || title.matches(".*\\d\\s+\\d+$")
            || title.isBlank();
    return new Line(raw, title, ch, unclear);
  }

  public static void validate(String title, String label) {
    if (clean(title).isEmpty()
        || title.length() > 500
        || key(title).length() > 500
        || label.length() > 100
        || title.contains("\0")
        || label.contains("\0"))
      throw new IllegalArgumentException("Check title (1–500) and chapter (up to 100 characters).");
  }
}
