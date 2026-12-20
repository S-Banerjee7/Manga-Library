package com.mangavault.telegram;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CalendarReportTest {
  @Test void realBoundariesAndRawLabels(){
    var p=CalendarReport.periods(LocalDate.of(2024,3,1));
    assertEquals(LocalDate.of(2024,2,26),p.getFirst().start());
    assertEquals(LocalDate.of(2024,2,1),p.get(1).prior());
    assertEquals(LocalDate.of(2023,1,1),p.getLast().prior());
    assertEquals("2.5",CalendarReport.number(CalendarReport.gain("003.20","5.7")));
    assertEquals(BigDecimal.ZERO,CalendarReport.gain("Special A","77"));
    assertEquals(BigDecimal.ZERO,CalendarReport.gain("50","30"));
    assertEquals(LocalDate.of(2025,12,29),CalendarReport.periods(LocalDate.of(2026,1,1)).getFirst().start());
  }
  @Test void annualFormats(){
    var current=new CalendarReport.Totals();
    current.add(LocalDate.of(2026,2,1),3,"Garden",BigDecimal.TEN);
    var c=new CalendarReport.Comparison(CalendarReport.periods(LocalDate.of(2026,3,1)).getLast(),current,new CalendarReport.Totals());
    assertTrue(CalendarReport.recap(c,true).contains("Feb · 10 chapters"));
    assertTrue(CalendarReport.recap(c,false).contains("Garden · +10"));
    assertFalse(CalendarReport.recap(c,false).contains("Feb ·"));
  }
}
