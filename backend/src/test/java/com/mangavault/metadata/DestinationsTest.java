package com.mangavault.metadata;

import com.mangavault.metadata.Destinations.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DestinationsTest {
  static final String url="https://mangadex.org/chapter/"+UUID.randomUUID();
  static final Provider down=new Provider("down","a",false,Map.of("A",url));
  static final Provider same=new Provider("same","b",true,Map.of("A",url));
  static final Provider wrong=new Provider("wrong","c",true,Map.of("A","https://mangadex.org/chapter/"+UUID.randomUUID()));
  static List<Decision> route(Map<String,Pin> mine,Map<String,Pin> shared,Provider... providers){
    return Destinations.resolve(new Context("edition","en",0,
        new Choices("",Map.of("edition/en",mine)),new Choices("",Map.of("edition/en",shared)),List.of(providers)));
  }
  @Test void neverSubstituteALabelAlone(){
    var title=Map.of("",new Pin("down",""));
    assertNull(route(title,Map.of(),down,wrong).getFirst().url());
    assertEquals("same",route(title,Map.of(),down,wrong,same).getFirst().via());
    var chapter=Map.of("A",new Pin("down",Destinations.identity("A",url)));
    var pending=route(chapter,Map.of(),down,wrong,same).getFirst();
    assertNull(pending.url());
    assertEquals(url,pending.ask());
    assertNull(route(chapter,Map.of(),down,wrong).getFirst().ask());
    assertNull(route(chapter,Map.of(),new Provider("down","a",true,wrong.urls())).getFirst().url());
  }
  @Test void aPersonalChoiceBeatsSharedRulesAndAnExactPinBeatsItsTitle(){
    var title=new Pin("wrong","");
    var chapter=new Pin("same",Destinations.identity("A",url));
    assertEquals("same",route(Map.of(),Map.of("",title,"A",chapter),wrong,same).getFirst().via());
    assertEquals("wrong",route(Map.of("",title),Map.of("A",chapter),wrong,same).getFirst().via());
    assertEquals("same",route(Map.of("",title,"A",chapter),Map.of(),wrong,same).getFirst().via());
  }
}
