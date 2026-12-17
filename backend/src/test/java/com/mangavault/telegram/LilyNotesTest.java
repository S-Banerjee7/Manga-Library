package com.mangavault.telegram;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class LilyNotesTest {
  @Test void captionsAndFileNames() {
    var note = new LilyNotes("Sky Trails","21");
    for (String input : new String[]{"Sky Trails\n[Chapter 21] Updated - Read Here",
        "[ch21] Sky Trails.pdf", "[021] [ED] Sky Trails\n[@public_feed]",
        "Sky Trails\n➥ Type: Novel\n➥ Chapters: 21\nRating: 8.5",
        "Sky Trails\n➥ Chapter 021 Uploaded", "Sky Trails 21"})
      assertEquals(note,LilyNotes.parse(input),input);
    assertEquals(new LilyNotes("Sky Trails","0"),LilyNotes.parse("Sky Trails chapter 0"));
    assertEquals(new LilyNotes("Sky Trails","1.5a"),LilyNotes.parse("Sky Trails Ch. 1.5a"));
    assertNull(LilyNotes.parse("Sky Trails"));
  }
}
