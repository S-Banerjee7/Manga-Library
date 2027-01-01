package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;
import com.mangavault.metadata.ReadingEvidence.Unit;
import java.util.*;
import org.junit.jupiter.api.Test;

class ReadingEvidenceTest {
  @Test void overlapRequiresSharedIdentityAndUniqueOrder(){
    Unit zero=new Unit("0","z",List.of("first"));
    Unit a=new Unit("Extra","a",List.of("first"));
    Unit b=new Unit("Extra","a",List.of("second"));
    Unit c=new Unit("2.5","c",List.of("second"));
    var merged=ReadingEvidence.merge(List.of(List.of(zero,a),List.of(b,c)));
    assertEquals(List.of("0","Extra","2.5"),merged.stream().map(Unit::label).toList());
    assertEquals(List.of("first","second"),merged.get(1).sources());
    assertTrue(ReadingEvidence.merge(List.of(List.of(zero,a),List.of(b,zero))).isEmpty());
    assertTrue(ReadingEvidence.merge(List.of(List.of(zero,a),List.of(c,b))).isEmpty());
    assertTrue(ReadingEvidence.merge(List.of(List.of(zero,a),List.of(new Unit("Extra","d",List.of("second")),c))).isEmpty());
    assertNull(ReadingEvidence.unit("dex:example","Extra","https://example.org/chapter/"+UUID.randomUUID()));
  }
}
