package com.mangavault.telegram;

import static com.mangavault.telegram.DeliveryPolicy.*;
import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class DeliveryPolicyTest {
  @Test void localTimeAndLimits(){
    var choice=new Rules(Set.of(Kind.Chapter),true,true,true,5,"Daily","23:30","22:00","07:00");
    var cap=new Rules(ALL,true,true,false,10,"Daily","08:00","06:30","08:00");
    var effective=new Effective(BASE,OPEN,cap,choice);
    assertTrue(effective.allows(Kind.Chapter));
    assertFalse(effective.allows(Kind.Season));
    assertEquals(10,effective.threshold());
    var start=Instant.parse("2026-12-31T15:00:00Z");
    assertEquals(Instant.parse("2027-01-01T02:30:00Z"),effective.due(start,start,ZoneId.of("Asia/Kolkata")).orElseThrow());
    var blocked=new Rules(ALL,true,false,false,1,"Daily","12:00","00:00","00:00");
    assertFalse(new Effective(BASE,blocked,OPEN,choice).allows(Kind.Chapter));
    var impossible=new Rules(ALL,true,true,false,1,"Daily","12:00","07:00","22:00");
    assertTrue(new Effective(BASE,OPEN,impossible,choice).due(start,start,ZoneOffset.UTC).isEmpty());
  }
  @Test void templatesEscapeDataAndOmitUnavailableActions(){
    for(var kind:Kind.values()){
      var result=ReadingLetter.render("https://example.org",ReadingLetter.defaults(kind),
        List.of(new ReadingLetter.Card("<script>","Chapter 8","7",null,null,"https://example.org/title/1#chapters")));
      assertFalse(result.html().contains("<script>"));
      assertTrue(result.html().contains("Manage alerts"));
      assertTrue(result.plain().contains("All chapters"));
      assertFalse(result.plain().contains("Read next"));
    }
    assertNull(ReadingDelivery.safe("http://example.org/path"));
    assertNull(ReadingDelivery.safe("javascript:test"));
    assertNull(ReadingDelivery.safe("https://user@example.org"));
  }
}
