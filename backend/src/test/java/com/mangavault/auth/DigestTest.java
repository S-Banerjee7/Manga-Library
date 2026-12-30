package com.mangavault.auth;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DigestTest {
  String site="https://example.org";
  @Test void backupOutcomeIsExplicit(){
    String body="FROM THE LIBRARY DESK\n• Dropbox backup · Administrative · uploaded and verified. See Database & Backup.\n";
    String subject=Gmail.digestSubject(body,"Updates");
    assertEquals("Dropbox backup verified",subject);
    String html=Gmail.digestHtml(site,subject,body);
    assertTrue(html.contains("Administrative backup"));
    assertFalse(html.contains("Account activity"));
    assertEquals("Check your Dropbox backup",Gmail.digestSubject(body.replace("and verified","but verification failed"),"Updates"));
  }
  @Test void groupedWithEscapedTitleAndConversation(){
    String body="FROM THE LIBRARY DESK\n• <b>reply</b>\n"+site+"/title/8#discussion\n\nNEW ON YOUR SHELVES\n• A & B · Chapter 12a\n";
    String html=Gmail.digestHtml(site,"Updates",body);
    assertTrue(html.contains("A &amp; B · Chapter 12a"));
    assertTrue(html.contains("&lt;b&gt;reply"));
    assertTrue(html.contains("href='"+site+"/title/8#discussion'"));
    assertTrue(html.contains("#delivery"));
    assertTrue(Gmail.plainDigest(body).contains("New chapters\n\n• A & B"));
  }
}
