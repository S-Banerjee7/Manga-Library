package com.mangavault.telegram;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class PagingTest {
  @Test void duplicateAndStaleAlertActions(){
    assertEquals(117,AlertRules.toggle(8,117,8));
    assertEquals(116,AlertRules.toggle(8,117,1));
    assertEquals(0,AlertRules.toggle(8,0,8));
    assertEquals(8,AlertRules.toggle(117,0,8));
    assertThrows(IllegalArgumentException.class,()->AlertRules.toggle(117,0,3));
    assertEquals(0,AlertRules.stateBit("Dropped"));
  }
  @Test void searchAndChapterCallbacksHandTheOriginalMessageToTheWorker(){
    var gateway=mock(TelegramGateway.class);
    var bot=mock(TelegramBot.class);
    var api=new TelegramApi(gateway,bot,null,null,null);
    when(gateway.accepts("test")).thenReturn(true);
    for(String command:List.of("/lookup abc book 1 0 1","/lookup abc book 1 0 0","/chapter #42 7")){
      when(bot.handle(0,4,7,command,99)).thenReturn(Map.of());
      var update=new ObjectMapper().readTree("""
          {"update_id":4,"callback_query":{"id":"tap","from":{"id":7},"data":"%s",
           "message":{"message_id":99,"chat":{"id":7,"type":"private"}}}}
          """.formatted(command));
      assertEquals(Map.of(),api.receive("test",update).getBody());
      verify(bot).handle(0,4,7,command,99);
    }
    verify(gateway,never()).send(any());
    verify(gateway,times(3)).acknowledge("tap");
  }

  @Test void shortMenuAndExamplesAreSeparate(){
    assertFalse(TelegramBot.HELP.contains("/dex"));
    assertFalse(TelegramBot.HELP.contains("Garden"));
    assertFalse(TelegramBot.HELP.contains("eight at a time"));
    assertTrue(TelegramBot.HELP.contains("/read — Save"));
    assertTrue(TelegramBot.HELP.contains("/chapter — Open"));
    assertTrue(TelegramBot.HELP.contains("/find — Browse"));
    assertTrue(TelegramBot.HELP.contains("/catalog — Look"));
  }

  @Test void pageButtonsEditOnlyTheTappedMessage(){
    var gateway=mock(TelegramGateway.class);
    var bot=mock(TelegramBot.class);
    var api=new TelegramApi(gateway,bot,null,null,null);
    when(gateway.accepts("test")).thenReturn(true);
    for(String command:List.of("/help 2","/help 1","/library 1","/library 0","/tracking 3","/latest page:2","/progress #8","/alert 16@4","/alert states","/alert details 0","/alert month@5","/alerts","/track 8@5","/cancel","/dismiss")){
      when(bot.handle(0,4,7,command)).thenReturn(TelegramBot.buttons(7,"Page",List.of(List.of(TelegramBot.tap("Next","/library 1")))));
      var update=new ObjectMapper().readTree("""
        {"update_id":4,"callback_query":{"id":"tap","from":{"id":7},"data":"%s",
         "message":{"message_id":99,"chat":{"id":7,"type":"private"}}}}
        """.formatted(command));
      var result=(Map<?,?>)api.receive("test",update).getBody();
      {
        assertEquals("editMessageText",result.get("method"));
        assertEquals(99L,result.get("message_id"));
      }
    }
  }
}
