package com.mangavault.common;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** For deliberate character questions only. Kept out of routine messages and provider context. */
public enum Characters {
  LILY(17, "Warm, graceful, welcoming and knowledgeable. Guide the reader gently."),
  MORIARTY(30, "Analytical, composed, pragmatic and mysterious. Use dry wit sparingly.");

  public final String voice;

  public final LocalDate birthday;
  Characters(int day, String voice) { this.voice=voice; birthday = LocalDate.of(2026, 12, day); }
  public String date() {
    return birthday.format(DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH));
  }
  public static long seniority() { return ChronoUnit.DAYS.between(LILY.birthday,MORIARTY.birthday); }
  public static String lilyReply() {
    return "My birthday is " + LILY.date() + ". I had a little time to arrange the shelves before Moriarty arrived.";
  }
  public static String moriartyReply() {
    return "Lily’s birthday is " + LILY.date() + ". Mine is " + MORIARTY.date()
        + ". She has " + seniority() + " days of seniority.";
  }
}
