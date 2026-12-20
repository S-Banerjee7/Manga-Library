package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;
import com.mangavault.metadata.MatchAssist.Item;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class MatchAssistTest {
  static MangaBaka.Results hits(String alias, String type, long id) {
    return MangaBaka.results(new ObjectMapper().readTree("""
        [{"state":"active","id":%d,"title":"Paper sky %d","type":"%s","total_chapters":40,
          "titles":[{"title":"%s"}]}]
        """.formatted(id,id,type,alias)),20);
  }

  String reason(String title, String edition, String chapter, MangaBaka.Results hits) {
    var item = new Item(1,0,title,edition,chapter);
    return MatchAssist.caution(item, MatchAssist.rank(item,hits),hits.truncated());
  }

  @Test void completeNamesOnly() {
    var set = hits("Late violets, early rain","manhwa",11);
    assertNull(reason("Late VIOLETS,   early rain",null,"003.20",set));
    assertNull(reason("Paper sky 11","manhwa","",set));
    for (String title : new String[]{"Late violets","early rain","Paper sky 12","Paper sky 11 novel",""})
      assertNotNull(reason(title,null,"",set));
    assertNotNull(reason("Paper sky 11","manga","",set));
    assertNotNull(reason("Paper sky 11",null,"40.1",set));
    assertNotNull(reason("Paper sky 11",null,"special",set));
    assertNotNull(reason("Bloom",null,"1",hits("Bloom","manga",12)));
    assertNotNull(reason("123456",null,"1",hits("123456","manga",12)));
    assertNotNull(reason("Paper sky 11",null,"",new MangaBaka.Results(set.hits(),true)));
  }

  @Test void punctuationCannotEraseChapterOrSeasonNumbers(){
    assertTrue(MatchAssist.sameSpelling("Doctor rebirth","Doctor-Rebirth"));
    assertFalse(MatchAssist.sameSpelling("Silver 1.2","Silver 12"));
    assertFalse(MatchAssist.sameSpelling("Silver 2-3","Silver 23"));
  }

  @Test void editionsAndAmbiguity() {
    var novels = hits("Silver violets","novel",12);
    assertNull(reason("Silver violets novel",null,"",novels));
    assertNull(reason("Silver violets","novel","",novels));
    assertNotNull(reason("Silver violets",null,"",novels));
    var both = new MangaBaka.Results(java.util.List.of(novels.hits().getFirst(),
        hits("Silver violets","manga",13).hits().getFirst()),false);
    assertNotNull(reason("Silver violets novel",null,"",both));
  }
}
