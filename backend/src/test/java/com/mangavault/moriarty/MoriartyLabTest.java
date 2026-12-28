package com.mangavault.moriarty;

import com.mangavault.recommendation.RecommendationProvider;
import static com.mangavault.moriarty.MoriartyLab.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MoriartyLabTest {
  @TempDir Path dir;
  final Reader reader=new Reader(7,true,false);
  final Model local=new Model("local","small",Pricing.VERIFIED_FREE,true,true,true,10);
  final Model other=new Model("other","small",Pricing.VERIFIED_FREE,true,true,true,10);
  final Clock clock=Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"),ZoneOffset.UTC);
  final List<Map<String,Object>> picks=List.of(Map.of("id",42,"format","manhwa","private","secret"),
      Map.of("id",10,"format","manga"),Map.of("id",22,"format","novel"));
  RecommendationProvider original(){
    var r=mock(RecommendationProvider.class);
    when(r.batch(7,"",List.of())).thenReturn(picks);
    return r;
  }
  Policy policy(Model... models){return new Policy(true,10,10,10,2,500,List.of(models));}
  @Test void onlyReordersAuthorizedResultsOnce(){
    var lab=new MoriartyLab(policy(local,other),new Budget(dir,clock),Map.of(
        "local",(m,items)->List.of(1,1,99),
        "other",(m,items)->{
          assertFalse(items.toString().contains("secret"));
          return List.of(1,2,0);
        }));
    var source=original();
    long start=System.nanoTime();
    var s=lab.begin(reader,Work.INTERACTIVE,source,"",List.of());
    var first=s.page(7,0,2);
    assertEquals(List.of(picks.get(1),picks.get(2)),first);
    assertEquals(List.of(picks.getFirst()),s.page(7,2,2));
    assertEquals(first,s.page(7,0,2));
    assertThrows(SecurityException.class,()->s.page(8,0,1));
    verify(source,times(1)).batch(7,"",List.of());
    System.out.println("Moriarty synthetic session microseconds "+(System.nanoTime()-start)/1000);
  }
  @Test void noConsentPaidUnknownAndExternalFailClosed() throws Exception {
    var paid=new Model("local","paid",Pricing.PAID,true,true,true,1);
    var unknown=new Model("local","maybe",Pricing.UNKNOWN,true,true,true,1);
    var remote=new Model("local","remote",Pricing.VERIFIED_FREE,false,true,true,1);
    var adapter=mock(Adapter.class);
    var lab=new MoriartyLab(policy(paid,unknown,remote),new Budget(dir,clock),Map.of("local",adapter));
    assertEquals(picks,lab.begin(reader,Work.INTERACTIVE,original(),"",List.of()).page(7,0,10));
    var off=new MoriartyLab(policy(local),new Budget(dir,clock),Map.of("local",adapter));
    assertEquals(picks,off.begin(new Reader(7,false,true),Work.INTERACTIVE,original(),"",List.of()).page(7,0,10));
    verifyNoInteractions(adapter);
  }
  @Test void cancellationAndCooldown() throws Exception {
    var adapter=mock(Adapter.class);
    when(adapter.order(any(),anyList())).thenAnswer(inv->{Thread.sleep(5000);return List.of(1,2,0);});
    var lab=new MoriartyLab(policy(local),new Budget(dir,clock),Map.of("local",adapter));
    for(int i=0;i<2;i++)assertEquals(picks,lab.begin(reader,Work.INTERACTIVE,original(),"",List.of()).page(7,0,10));
    verify(adapter,times(1)).order(any(),anyList());
  }
  @Test void concurrentReservationsSurviveReopen() throws Exception {
    var p=policy(local);
    try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
      var results=new ArrayList<Future<Boolean>>();
      for(int i=0;i<30;i++)results.add(pool.submit(()->new Budget(dir,clock).take(p,local,reader,Work.BACKGROUND)));
      int accepted=0;
      for(var result:results)if(result.get())accepted++;
      assertEquals(8,accepted);
    }
    var reopened=new Budget(dir,clock);
    assertTrue(reopened.take(p,local,reader,Work.INTERACTIVE));
    assertTrue(reopened.take(p,local,reader,Work.INTERACTIVE));
    assertFalse(reopened.take(p,local,reader,Work.INTERACTIVE));
    assertTrue(new Budget(dir,Clock.offset(clock,Duration.ofDays(1))).take(p,local,reader,Work.INTERACTIVE));
  }
  @Test void sharedProviderAndReaderLimits() throws Exception {
    var second=new Model("local","larger",Pricing.VERIFIED_FREE,true,true,true,10);
    var p=new Policy(true,1,1,10,2,500,List.of(local,second,other));
    var b=new Budget(dir,clock);
    assertTrue(b.take(p,local,reader,Work.INTERACTIVE));
    assertFalse(b.take(p,second,new Reader(8,true,false),Work.INTERACTIVE));
    assertFalse(b.take(p,other,reader,Work.INTERACTIVE));
    assertTrue(b.take(p,other,new Reader(8,true,false),Work.INTERACTIVE));
  }
}
