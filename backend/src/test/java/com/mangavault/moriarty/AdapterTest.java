package com.mangavault.moriarty;

import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class AdapterTest {
  @Test void testedWhileDisabledWithNoNormalDispatch(){
    var policy=new MoriartyTest.FixturePolicy(){
      @Override Controls controls(){return new Controls(true,true,true,true,true,true,true,100,100,0,0);}
      @Override List<Registry.Route> routes(){return List.of(new Registry.Route("groq","model","Fast",1,false,false,true,0,0,true));}
      @Override public long begin(long id,String p,Prompts t,String m,String channel){return channel.equals("Test")?1:0;}
    };
    var router=new Router(policy,new MockEnvironment().withProperty("MORIARTY_GROQ_KEY","fixture"),null){
      @Override List<Integer> call(Model model,Prompts task,Prompts.Evidence e){return List.of(1,0);}
    };
    assertTrue(router.candidates(Prompts.SEARCH,false).isEmpty());
    assertEquals("Passed",router.probe(2,"groq","model","Text"));
    assertTrue(router.candidates(Prompts.SEARCH,false).isEmpty());
  }
  @Test void multimodalEnvelopeAndSensitiveText(){
    for(String p:List.of("groq","openrouter","cloudflare")){
      var m=new Router.Model(p,"demo/book:free","",true,null);
      var payload=Router.payload(m,Prompts.LILY,"chapter",128,new byte[]{1,2,3},null);
      assertTrue(payload.toString().contains("data:image/png;base64,AQID"));
      if(p.equals("openrouter"))assertTrue(payload.toString().contains("allow_fallbacks=false"));
      assertTrue(Router.payload(m,Prompts.SEARCH,"book",128,null,"Tools").containsKey("tools"));
      assertTrue(Router.payload(m,Prompts.SEARCH,"book",128,null,"Structured").containsKey("response_format"));
      for(String raw:List.of("name@example.invalid","chat_id: 23456","API_KEY: example","my password is secret","Bearer abc"))
        assertThrows(IllegalArgumentException.class,()->Router.payload(m,Prompts.LILY,raw,128,null,null));
    }
  }
}
