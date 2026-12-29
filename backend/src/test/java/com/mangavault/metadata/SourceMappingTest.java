package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class SourceMappingTest {
  final ObjectMapper json=new ObjectMapper();
  SourceMapping mapping(String method,String rows,String label) {
    return new SourceMapping("test",method,UUID.randomUUID().toString(),"manga","en","alpha",
        "https://example.org/series/{id}?page={page}","https://example.org/read/{chapter}",
        rows,label,"","","","synthetic test",2,8,10,false);
  }

  @Test void boundedMappings(){
    var m=mapping("json","data.items","chapter");
    m.validate();
    var rows=m.parse(json,"{\"data\":{\"items\":[{\"chapter\":\"12.5a\"},{\"chapter\":\"12.5b\"},{\"chapter\":\"12.5a\"}]}}");
    assertEquals(2,rows.size());
    assertEquals("https://example.org/read/12.5b",rows.getFirst().readerUrl());
    assertEquals("Prologue",mapping("html",".entry",".num").parse(json,
        "<article class=entry><b class=num>Prologue</b></article>").getFirst().label());
    for(String method:List.of("xml","rss","atom")){
      var source=mapping(method,"item","title");
      assertEquals("20",source.parse(json,"<item><title>20</title></item>").getFirst().label());
      assertThrows(IllegalArgumentException.class,()->source.parse(json,"<!DOCTYPE sample><item/>"));
    }
    assertThrows(IllegalArgumentException.class,()->mapping("html","item:has(b)","a").validate());
    assertThrows(IllegalArgumentException.class,()->m.parse(json,"{}"));
  }

  @Test void destinationAndResponsePolicy() throws Exception {
    for(String value:List.of("127.0.0.1","10.0.0.2","192.168.2.3","169.254.169.254","::1","100.65.1.2","0.0.0.0"))
      assertThrows(IOException.class,()->SourceTransport.pin(value));
    for(String value:List.of("https://user@example.org/","http://example.org/","https://127.0.0.1/","https://localhost/","https://example.org:8443/"))
      assertThrows(IllegalArgumentException.class,()->SourceTransport.address(value));
    String ok="HTTP/1.0 200 OK\r\nContent-Length: 2\r\n\r\nok";
    assertEquals("ok",SourceTransport.response(new ByteArrayInputStream(ok.getBytes(StandardCharsets.US_ASCII))));
    for(String raw:List.of(ok.replace("200","302"),ok+"x",ok.replace("Content-Length","Transfer-Encoding")))
      assertThrows(IOException.class,()->SourceTransport.response(new ByteArrayInputStream(raw.getBytes(StandardCharsets.US_ASCII))));
  }
}
