package com.mangavault.library;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import org.junit.jupiter.api.Test;

class ReportingDayTest {
  @Test void dateBoundariesAreLocal() {
    long epoch=Instant.parse("2026-12-31T18:00:00Z").getEpochSecond();
    assertEquals(LocalDate.of(2026,12,31),Reading.reportDay(epoch,ZoneId.of("Asia/Kolkata")));
    assertEquals(LocalDate.of(2027,1,1),Reading.reportDay(epoch,ZoneId.of("Asia/Tokyo")));
    ZoneId eastern=ZoneId.of("America/New_York");
    for(String stamp:new String[]{"2026-11-01T05:30:00Z","2026-11-01T06:30:00Z"})
      assertEquals(LocalDate.of(2026,11,1),Reading.reportDay(Instant.parse(stamp).getEpochSecond(),eastern));
    long next=Instant.parse("2026-03-01T00:00:00Z").getEpochSecond();
    assertEquals(LocalDate.of(2026,2,28),Reading.reportDay(next,ZoneId.of("Pacific/Honolulu")));
    assertEquals(LocalDate.of(2026,3,1),Reading.reportDay(next,ZoneId.of("Pacific/Kiritimati")));
  }
}
