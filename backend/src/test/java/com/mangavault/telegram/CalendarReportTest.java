package com.mangavault.telegram;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.List;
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
  @Test void forwardGainAcrossBoundaries(){
    var steps=List.of("0","50","20","21","50","51");
    for(String region:List.of("Asia/Kolkata","UTC","America/New_York")){
      var zone=ZoneId.of(region);
      for(var day:List.of(LocalDate.of(2026,12,29),LocalDate.of(2026,3,6),LocalDate.of(2026,10,30))){
        var totals=new CalendarReport.Totals();
        for(int i=0;i<5;i++){
          var date=day.plusDays(i);
          var instant=date.atStartOfDay(zone).toInstant();
          assertEquals(date.minusDays(1),instant.minusSeconds(1).atZone(zone).toLocalDate());
          var gain=CalendarReport.gain(steps.get(i),steps.get(i+1));
          assertEquals(List.of(50,0,1,29,1).get(i),gain.intValueExact());
          totals.add(instant.atZone(zone).toLocalDate(),1,"Garden",gain);
        }
        assertEquals(81,totals.gain.intValueExact());
        assertEquals(5,totals.days.size());
      }
    }
    for(String raw:List.of("","Special","Vol. 3 Ch. 5","Prologue"))
      assertEquals(BigDecimal.ZERO,CalendarReport.gain(raw,"50"));
    assertEquals("115",CalendarReport.number(CalendarReport.gain("10.50","125.5")));
    assertEquals(BigDecimal.ZERO,CalendarReport.gain("10a","10b"));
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
