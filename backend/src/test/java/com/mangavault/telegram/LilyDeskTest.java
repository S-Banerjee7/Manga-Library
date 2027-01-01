package com.mangavault.telegram;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class LilyDeskTest {
  @Test void followsVerifiedPartsAndDeclinesGaps(){
    var labels=java.util.List.of("87","86b","86.5","86a","86");
    assertEquals("86b",LilyDesk.advance("86",2,labels));
    assertEquals("86.5",LilyDesk.advance("86a",2,labels));
    assertNull(LilyDesk.advance("86",1,java.util.List.of("86","88")));
    assertNull(LilyDesk.advance("86",1,java.util.List.of("86","86b")));
    assertNull(LilyDesk.advance("86",1,java.util.List.of("86","87-88")));
    assertNull(LilyDesk.advance("86.5",1,java.util.List.of()));
  }
  @Test void narrowsRecentQuestionAndLeavesIndependentRequestsAlone(){
    assertEquals("completed manhwa rated above four",LilyDesk.refine("Only those rated above 4","completed manhwa"));
    assertEquals("fantasy without romance",LilyDesk.refine("Without romance","fantasy"));
    assertEquals("my stats",LilyDesk.refine("my stats","fantasy"));
    assertEquals("recommend manga",LilyDesk.refine("mujhe manga suggest karo",""));
  }
}
