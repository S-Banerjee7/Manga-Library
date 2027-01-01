package com.mangavault.telegram;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
class AttachmentReaderTest {
  @Test void boundedImagesAndText()throws Exception{
    assertThrows(IOException.class,()->AttachmentReader.image(new byte[9]));
    assertThrows(IOException.class,()->AttachmentReader.text(new byte[65537]));
    assertThrows(IOException.class,()->AttachmentReader.pdf("unverified".getBytes(),true));
    var out=new ByteArrayOutputStream();
    javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(240,200,1),"jpg",out);
    assertEquals(240,javax.imageio.ImageIO.read(new ByteArrayInputStream(AttachmentReader.image(out.toByteArray()))).getWidth());
    assertTrue(LilyCapabilities.localCheck("Documents"));
  }
}
