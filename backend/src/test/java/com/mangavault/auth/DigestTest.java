package com.mangavault.auth;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DigestTest {
  String site="https://example.org";
  @Test void writeSyntheticBrowserExamples() throws java.io.IOException {
    var target=java.nio.file.Files.createDirectories(java.nio.file.Path.of("target","mail-fixtures"));
    String body="FROM THE LIBRARY DESK\n• Dropbox backup · Administrative · uploaded and verified. See Database & Backup.\n";
    java.nio.file.Files.writeString(target.resolve("single.html"),Gmail.digestHtml(site,Gmail.digestSubject(body,"Updates"),body));
    body+="• A reply on "+"LongTitle".repeat(18)+"\n"+site+"/title/8#discussion\nNEW ON YOUR SHELVES\n• A & B · Chapter 12a\n";
    java.nio.file.Files.writeString(target.resolve("mixed.html"),Gmail.digestHtml(site,"New chapters and account updates",body));
  }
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
