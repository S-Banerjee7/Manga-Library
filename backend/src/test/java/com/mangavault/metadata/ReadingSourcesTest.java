package com.mangavault.metadata;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class ReadingSourcesTest {
  final ObjectMapper json=new ObjectMapper();
  @Test void exactEditionAndLabel(){
    assertEquals("",ReadingSources.series("https://webtoons.com.evil.invalid/en/fantasy/test/list?title_no=4"));
    assertTrue(ReadingSources.series("https://www.webtoons.com/en/fantasy/test/list?title_no=4").startsWith("wt:"));
    var rows=ReadingSources.parts("Garden",json.readTree("""
        [{"ns":0,"title":"Garden/Chapter I"},{"ns":0,"title":"Garden II/Chapter II"},
        {"ns":1,"title":"Garden/Chapter III"},{"ns":0,"title":"Garden/Index"}]
        """)).items();
    assertEquals(1,rows.size());
    assertEquals("https://en.wikisource.org/wiki/Garden/Chapter_I",rows.getFirst().readerUrl());
  }
  @Test void feedLinksAreSameHostAndUnambiguous(){
    var mapping=new SourceMapping("garden","json",UUID.randomUUID().toString(),"novel","en","garden",
        "https://example.org/{id}","{link}","items","chapter","","","","permission",1,12,3,false);
    mapping.validate();
    String sample="{\"chapter\":\"12.5b\",\"link\":\"https://example.org/read/7\"}";
    String doc="{\"items\":["+sample+"]}";
    var row=mapping.parse(json,doc).getFirst();
    assertEquals("12.5b",row.label());
    assertEquals("https://example.org/read/7",row.readerUrl());
    assertThrows(IllegalArgumentException.class,()->mapping.parse(json,doc.replace("example.org","other.org")));
    assertThrows(IllegalArgumentException.class,()->mapping.parse(json,doc.replace(sample,sample+","+sample.replace("/7","/8"))));
  }
}
