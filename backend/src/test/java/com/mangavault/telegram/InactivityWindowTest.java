package com.mangavault.telegram;

import static org.mockito.Mockito.*;
import com.mangavault.common.WorkWindow;
import com.mangavault.library.Library;
import org.junit.jupiter.api.Test;

class InactivityWindowTest {
  @Test void idleTickDoesNotConsumeTheNextActiveSweep(){
    var library=mock(Library.class);
    var window=mock(WorkWindow.class);
    when(window.idle()).thenReturn(true,false,false);
    var news=spy(new LilyNews(null,null,null,window,library,mock(TelegramGateway.class),null,null,null));
    news.delivery=mock(ReadingDelivery.class);
    doNothing().when(news).collect();
    doNothing().when(news).sendMail();
    news.sweep();
    verifyNoInteractions(library,news.delivery);
    news.sweep();
    news.sweep();
    verify(library,times(1)).holdInactive();
    verify(news.delivery,times(2)).sweep();
  }
}
