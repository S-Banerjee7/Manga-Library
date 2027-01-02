package com.mangavault.metadata;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import com.mangavault.library.Library;
import tools.jackson.databind.ObjectMapper;

class LilySearchTest {
  final Library library=mock(Library.class);
  final Releases releases=mock(Releases.class);
  final MetadataProvider provider=mock(MetadataProvider.class);
  final ReleaseClient client=mock(ReleaseClient.class);
  final LilySearch search=new LilySearch(library,releases,provider,client);

  @SuppressWarnings("unchecked")
  String button(Map<String,Object> card,String name) {
    var keyboard=(List<List<Map<String,String>>>)((Map<?,?>)card.get("reply_markup")).get("inline_keyboard");
    String callback=keyboard.stream().flatMap(List::stream).filter(x->x.get("text").contains(name))
        .findFirst().orElseThrow().get("callback_data");
    assertTrue(callback.startsWith("/lookup ") && callback.length()<=64);
    return callback.substring(8);
  }

  @Test void chaptersGoBackAndForthWithoutLosingTheEndOfABatch(){
    when(provider.enabled()).thenReturn(true);
    when(library.list(eq(1L),anyMap())).thenReturn(new Library.Page(List.of(),0));
    String uuid="018436d2-20f8-4614-a058-34b6327bb273";
    when(client.searchDex("Blue%20Sky")).thenReturn(new ObjectMapper().readTree("""
        {"data":[{"id":"%s","attributes":{"title":{"en":"Blue Sky"}}}]}
        """.formatted(uuid)));
    var items=IntStream.rangeClosed(1,9).mapToObj(i->new ReleaseClient.Release(""+i,"","","https://example.org/"+i)).toList();
    when(client.page("dex:"+uuid,1)).thenReturn(new ReleaseClient.Page(items,true));
    when(client.page("dex:"+uuid,2)).thenReturn(new ReleaseClient.Page(List.of(new ReleaseClient.Release("0","","","https://example.org/0")),false));
    var start=search.begin(1,7,"Blue Sky",false,false);
    verifyNoInteractions(client);
    String dex=button(start,"MangaDex");
    assertTrue(search.open(1,8,dex).toString().contains("expired"));
    assertTrue(search.open(2,7,dex).toString().contains("expired"));
    var first=search.open(1,7,dex);
    assertTrue(first.toString().contains("https://example.org/9"));
    var last=search.open(1,7,button(first,"Next"));
    assertTrue(last.toString().contains("Chapter 1 ↗"));
    var jump=search.open(1,7,button(first,"Jump to chapter"));
    assertEquals(last,search.open(1,7,button(jump,"1")));
    assertTrue(search.open(2,7,button(first,"Jump to chapter")).toString().contains("expired"));
    var older=search.open(1,7,button(last,"Next"));
    assertTrue(older.toString().contains("Chapter 0 ↗"));
    assertEquals(last,search.open(1,7,button(older,"Previous")));
    assertEquals(first,search.open(1,7,button(last,"Previous")));
    verify(client,times(1)).page("dex:"+uuid,1);
  }

  @Test void catalogueAndReadingSourcesStaySeparate(){
    when(provider.enabled()).thenReturn(true);
    var start=search.begin(1,7,"Garden",true,false);
    assertFalse(start.toString().contains("MangaDex"));
    var empty=search.open(1,7,button(start,"MangaUpdates"));
    verify(client).find("Garden");
    assertTrue(empty.toString().contains("No matches"));
    assertEquals(start,search.open(1,7,button(empty,"Sources")));
    assertTrue(search.open(1,7,"expired dex 0").toString().contains("expired"));
  }

  @Test void matchesOnlyKnownSeriesReferences(){
    assertTrue(ChapterReaders.matchesReference("https://www.mangaupdates.com/series/abc/garden","abc"));
    assertTrue(ChapterReaders.matchesReference("10","a"));
    assertFalse(ChapterReaders.matchesReference("https://example.org/series/abc/garden","abc"));
    assertFalse(ChapterReaders.matchesReference("https://www.mangaupdates.com/series/abcd/garden","abc"));
  }

  @Test void savedReadersWorkOfflineAndNeverSendPrivateTitles(){
    Map<String,Object> e=Map.of("title","Private","id",4L,"feed","wt:fixture");
    when(library.list(eq(1L),anyMap())).thenReturn(new Library.Page(List.of(e),1));
    when(library.one(1,4)).thenReturn(e);
    when(releases.read("wt:fixture")).thenReturn(List.of(
        new ReleaseClient.Release("12.10","","","https://example.org/12.10"),
        new ReleaseClient.Release("13","","","javascript:bad")));
    var card=search.open(1,7,button(search.begin(1,7,"Private",false,false),"WEBTOON"));
    assertTrue(card.toString().contains("https://example.org/12.10"));
    assertFalse(card.toString().contains("javascript:"));
    verifyNoInteractions(client);
  }
}
