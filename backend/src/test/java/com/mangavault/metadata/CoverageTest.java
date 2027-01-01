package com.mangavault.metadata;
import com.mangavault.metadata.ReleaseClient.Release;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoverageTest {
  Release row(String label,String url){
    return new Release(label,null,"",url==null?null:"https://example.org/"+url);
  }
  @Test void neverCountMissingConflictingOrReusedDestinations(){
    var result=SourceManager.measure(List.of(row("1","a"),row("1","a"),row("1.5","b"),row("2","c"),
        row("2","d"),row("3",null),row("4","e"),row("5","e"),row("Special","s")));
    assertEquals(Set.of("1","1.5","Special"),result.links());
    assertEquals(7,result.labels());
    assertEquals(3,result.conflicts());
    assertEquals(1,result.repeated());
  }
}
