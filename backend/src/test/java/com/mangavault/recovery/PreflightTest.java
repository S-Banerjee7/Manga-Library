package com.mangavault.recovery;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class PreflightTest {
  @Test void identityAndSanitizedStages(){
    String mode="?sslMode=VERIFY_IDENTITY";
    assertTrue(MigrationGate.verifiedMode(mode+"&x=y"));
    for(String bad:new String[]{"","?sslMode=REQUIRED",mode+"&sslmode=DISABLED",mode+"&sslMode=VERIFY_IDENTITY"})
      assertFalse(MigrationGate.verifiedMode(bad));
    assertEquals("authentication",MigrationGate.category(new SQLException("private","28000")));
    assertEquals("handshake",MigrationGate.category(new SQLException("private","08001",new javax.net.ssl.SSLHandshakeException("private"))));
    assertEquals("network-timeout",MigrationGate.category(new SQLException(new java.net.SocketTimeoutException())));
  }
}
