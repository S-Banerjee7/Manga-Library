package com.mangavault.telegram;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class LilyDeskTest {
  @Test void narrowsRecentQuestionAndLeavesIndependentRequestsAlone(){
    assertEquals("completed manhwa rated above four",LilyDesk.refine("Only those rated above 4","completed manhwa"));
    assertEquals("fantasy without romance",LilyDesk.refine("Without romance","fantasy"));
    assertEquals("my stats",LilyDesk.refine("my stats","fantasy"));
    assertEquals("recommend manga",LilyDesk.refine("mujhe manga suggest karo",""));
  }
}
