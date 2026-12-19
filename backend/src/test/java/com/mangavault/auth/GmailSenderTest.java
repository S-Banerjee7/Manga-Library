package com.mangavault.auth;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;

class GmailSenderTest {
  @Test
  void verificationAndDigestUseTheSiteNameAndConfiguredAddress() throws Exception {
    var headers = new ArrayList<String>();
    var environment = new MockEnvironment().withProperty("MAIL_FROM", "sender@gmail.com")
        .withProperty("PUBLIC_URL", "https://example.invalid");
    var mail = new Gmail(new ObjectMapper(), environment) {
      @Override String bearer() { return "fixture"; }
      @Override String post(String url, String body, String access) throws Exception {
        var raw = json.readTree(body).path("raw").asString("");
        var message = new String(Base64.getUrlDecoder().decode(raw), UTF_8);
        org.junit.jupiter.api.Assertions.assertTrue(message.contains("multipart/alternative"));
        org.junit.jupiter.api.Assertions.assertTrue(message.contains("text/html"));
        org.junit.jupiter.api.Assertions.assertTrue(message.contains("text/plain"));
        org.junit.jupiter.api.Assertions.assertTrue(message.contains(headers.isEmpty()?"Verify your Gmail":"New chapters"));
        headers.add(message.lines().findFirst().orElseThrow());
        return "{}";
      }
    };
    mail.send("reader@gmail.com", "bind", "example");
    mail.digest("reader@gmail.com", "NEW ON YOUR SHELVES\nChapter update");
    String expected = "From: Glypharyn <sender@gmail.com>";
    assertEquals(List.of(expected, expected), headers);
  }
}
