package com.mangavault.moriarty;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;

class InvestigationTest {
  static final String response="""
      {"order":[1,0],"answer":"Check the second edition first.","notes":["Compare aliases.","Check the reset."]}
      """;
  @Test void enforceAdvisoryShape(){
    var r=new Router(null,new MockEnvironment(),new ObjectMapper());
    assertEquals(List.of(1,0),r.advice(response,2).order());
    for(String body:List.of(response.replace("1,0","1,1"),response.replace("1,0","1,2"),
        response.replace("Check the reset.","https://invalid.example/"),
        response.replace("Compare aliases.","<script>"),response+" {}",
        response.replace("\"order\"","\"approve\":true,\"order\""),response.replace(",\"Check the reset.\"","")))
      assertThrows(RuntimeException.class,()->r.advice(body,2));
  }
  @Test void complexTaskRetriesWithoutBroadeningAccess(){
    var env=new MockEnvironment();
    for(String provider:List.of("GROQ","OPENROUTER")){
      var key="MORIARTY_"+provider;
      env.setProperty(key+"_KEY","fixture");
      env.setProperty(key+"_MODEL",provider.equals("GROQ")?"openai/gpt-oss-20b":"demo/a:free");
      env.setProperty(key+"_FREE_ZDR_UNTIL",java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString());
    }
    env.setProperty("MORIARTY_GROQ_REASON_MODEL","openai/gpt-oss-120b");
    var policy=new Governance(null){
      @Override Controls controls(){return new Controls(true,true,true,true,true,true,true,4,20,0,0);}
      @Override public boolean reserve(long id,String name,Prompts task){return id!=8;}
    };
    var calls=new java.util.concurrent.CopyOnWriteArrayList<String>();
    var r=new Router(policy,env,new ObjectMapper()){
      @Override String complete(Model model,Prompts task,String data,int tokens){
        calls.add(model.model());
        return model.name().equals("groq")?"malformed":response;
      }
    };
    var evidence=List.of("Chapter 2","Chapter 2b");
    assertTrue(r.explain(1,Prompts.MATCH,"Check labels",evidence).assisted());
    assertTrue(r.explain(1,Prompts.MATCH,"Check labels",evidence).assisted());
    assertFalse(r.explain(8,Prompts.MATCH,"Check labels",evidence).assisted());
    assertFalse(r.explain(1,Prompts.MATCH,"person@example.invalid",evidence).assisted());
    assertEquals(List.of("openai/gpt-oss-120b","demo/a:free"),calls);
    assertFalse(r.model("cloudflare").ready());
    assertFalse(r.status().toString().contains("fixture"));
  }
}
