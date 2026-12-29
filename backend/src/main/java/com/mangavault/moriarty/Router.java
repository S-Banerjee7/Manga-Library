package com.mangavault.moriarty;

import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
class Router {
  final Governance policy;
  final Environment env;
  final ObjectMapper json;
  private static final class Client {
    static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
        .followRedirects(HttpClient.Redirect.NEVER).build();
  }
  private final Semaphore slots=new Semaphore(2);
  private final Map<String,Instant> retry=new ConcurrentHashMap<>();
  private final Set<String> active=ConcurrentHashMap.newKeySet();
  record Result(List<Integer> order,boolean assisted) {}
  record Model(String name,String model,String endpoint,boolean ready,Instant retryAt) {}
  private String key(String name) {
    return env.getProperty("MORIARTY_"+name.toUpperCase(Locale.ROOT)+"_KEY","").strip();
  }
  Model model(String name) {
    boolean groq=name.equals("groq");
    String prefix="MORIARTY_"+name.toUpperCase(Locale.ROOT);
    String model=env.getProperty(prefix+"_MODEL","").strip();
    boolean reviewed=false;
    try {
      var until=LocalDate.parse(env.getProperty(prefix+"_FREE_ZDR_UNTIL",""));
      var today=LocalDate.now(ZoneOffset.UTC);
      reviewed=!until.isBefore(today) && !until.isAfter(today.plusDays(30));
    }catch(DateTimeException ignored){}
    boolean valid=groq ? Set.of("openai/gpt-oss-20b","openai/gpt-oss-120b","qwen/qwen3.8-27b").contains(model)
        :model.matches("[a-zA-Z0-9_.-]{1,60}/[a-zA-Z0-9_.-]{1,90}:free");
    return new Model(name,valid?model:"",groq?"https://api.groq.com/openai/v1/chat/completions":
        "https://openrouter.ai/api/v1/chat/completions",valid && reviewed && !key(name).isBlank(),retry.get(name));
  }
  Map<String,Object> status(){
    return Map.of("models",List.of(model("groq"),model("openrouter")),"active",2-slots.availablePermits());
  }
  static List<Integer> validated(String value,int n){
    if(value==null || value.length()>120 || !value.matches("\\s*\\[\\s*\\d{1,2}(?:\\s*,\\s*\\d{1,2})*\\s*]\\s*"))
      throw new IllegalArgumentException();
    var order=Arrays.stream(value.replaceAll("[\\[\\]\\s]","").split(",")).map(Integer::parseInt).toList();
    if(order.size()!=n || new HashSet<>(order).size()!=n || order.stream().anyMatch(i->i>=n))
      throw new IllegalArgumentException();
    return order;
  }
  private List<Integer> call(Model model,Prompts task,Prompts.Evidence input) throws Exception {
    Map<String,Object> payload=new HashMap<>();
    payload.put("model",model.model);
    payload.put("messages",List.of(Map.of("role","system","content",task.instruction),
        Map.of("role","user","content",input.payload())));
    payload.put("temperature",0);
    payload.put("max_tokens",384);
    if(model.name.equals("openrouter"))
      payload.put("provider",Map.of("zdr",true,"data_collection","deny","allow_fallbacks",false,
          "max_price",Map.of("prompt",0,"completion",0,"request",0)));
    var request=HttpRequest.newBuilder(URI.create(model.endpoint)).timeout(Duration.ofSeconds(4))
        .header("Content-Type","application/json").header("Authorization","Bearer "+key(model.name))
        .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build();
    var response=Client.HTTP.send(request,HttpResponse.BodyHandlers.ofInputStream());
    try(var stream=response.body()){
      if(response.statusCode()!=200){
        long delay=response.headers().firstValueAsLong("Retry-After").orElse(120);
        retry.put(model.name,Instant.now().plusSeconds(Math.max(120,Math.min(delay,86400))));
        throw new IllegalStateException();
      }
      var bytes=stream.readNBytes(16385);
      if(bytes.length>16384)throw new IllegalStateException();
      return validated(json.readTree(bytes).at("/choices/0/message/content").asString(),input.rows().size());
    }
  }
  Result order(long id,Prompts task,Prompts.Evidence input){
    var baseline=new Result(IntStream.range(0,input.rows().size()).boxed().toList(),false);
    var controls=policy.controls();
    long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(7);
    for(String name:controls.preferGroq()?List.of("groq","openrouter"):List.of("openrouter","groq")){
      var m=model(name);
      if(!m.ready || m.retryAt!=null && m.retryAt.isAfter(Instant.now()) || !active.add(name))continue;
      if(!slots.tryAcquire()){active.remove(name);break;}
      boolean launched=false;
      try{
        if(System.nanoTime()>=deadline || !policy.reserve(id,name,task))continue;
        var pending=new FutureTask<>(()->call(m,task,input));
        Thread.startVirtualThread(()->{try{pending.run();}finally{slots.release();active.remove(name);}});
        launched=true;
        try{
          var result=pending.get(Math.min(TimeUnit.SECONDS.toNanos(4),deadline-System.nanoTime()),TimeUnit.NANOSECONDS);
          return new Result(result,true);
        }catch(InterruptedException stop){
          pending.cancel(true); Thread.currentThread().interrupt();break;
        }catch(ExecutionException|TimeoutException failed){
          pending.cancel(true);
          retry.merge(name,Instant.now().plusSeconds(90),(a,b)->a.isAfter(b)?a:b);
        }
      }catch(RuntimeException unavailable){break;}
      finally{if(!launched){active.remove(name);slots.release();}}
    }
    return baseline;
  }
}
