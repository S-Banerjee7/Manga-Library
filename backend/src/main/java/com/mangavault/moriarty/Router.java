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
  private final Map<FutureTask<Result>,Long> running=new ConcurrentHashMap<>();
  private final Map<Long,Long> readerVersion=new ConcurrentHashMap<>();
  synchronized void cancel(long id){
    readerVersion.merge(id,1L,Long::sum);
    running.forEach((job,owner)->{if(owner==id)job.cancel(true);});
    recent.asMap().keySet().removeIf(key->key.actor==id);
  }
  private final java.util.concurrent.atomic.AtomicLong generation=new java.util.concurrent.atomic.AtomicLong();
  private record Key(long actor,Prompts task,Object input){}
  private final com.github.benmanes.caffeine.cache.Cache<Key,Result> recent=
      com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumSize(60)
          .expireAfterWrite(Duration.ofMinutes(10)).build();
  synchronized void cancel(){
    generation.incrementAndGet();
    running.keySet().forEach(job->job.cancel(true));
    recent.invalidateAll();
  }
  record Health(long latencyMs,String outcome){}
  private final Map<String,Health> diagnostics=new ConcurrentHashMap<>();
  record Result(List<Integer> order,boolean assisted,String answer,List<String> notes) {
    Result(List<Integer> order,boolean assisted){this(order,assisted,"",List.of());}
  }
  record Brief(String data,int count){}
  record Model(String name,String model,String endpoint,boolean ready,Instant retryAt) {}
  private String key(String name) {
    return env.getProperty("MORIARTY_"+name.toUpperCase(Locale.ROOT)+"_KEY","").strip();
  }
  Model model(String name) {return model(name,false);}
  Model model(String name,boolean deep) {
    boolean groq=name.equals("groq");
    String prefix="MORIARTY_"+name.toUpperCase(Locale.ROOT);
    String model=env.getProperty(prefix+"_MODEL","").strip();
    if(deep)model=env.getProperty(prefix+"_REASON_MODEL","").strip().isEmpty()?model:env.getProperty(prefix+"_REASON_MODEL").strip();
    boolean reviewed=false;
    try {
      var until=LocalDate.parse(env.getProperty(prefix+"_FREE_ZDR_UNTIL",""));
      var today=LocalDate.now(ZoneOffset.UTC);
      reviewed=!until.isBefore(today) && !until.isAfter(today.plusDays(30));
    }catch(DateTimeException ignored){}
    if(name.equals("cloudflare")){
      boolean enabled=env.getProperty(prefix+"_ENABLED",Boolean.class,false);
      boolean valid=Set.of("@cf/meta/llama-3.3-70b-instruct-fp8-fast","@cf/meta/llama-3.1-8b-instruct-fast").contains(model);
      return new Model(name,valid?model:"","https://api.cloudflare.com/client/v4/accounts/{account}/ai/v1/chat/completions",
          enabled && reviewed && valid && env.getProperty(prefix+"_ACCOUNT","").matches("[a-f0-9]{32}") && !key(name).isBlank(),retry.get(name));
    }
    boolean valid=groq ? Set.of("openai/gpt-oss-20b","openai/gpt-oss-120b").contains(model)
        :model.matches("[a-zA-Z0-9_.-]{1,60}/[a-zA-Z0-9_.-]{1,90}:free");
    return new Model(name,valid?model:"",groq?"https://api.groq.com/openai/v1/chat/completions":
        "https://openrouter.ai/api/v1/chat/completions",valid && reviewed && !key(name).isBlank(),retry.get(name));
  }
  Map<String,Object> status(){
    return Map.of("models",List.of(model("groq"),model("openrouter"),model("cloudflare")),"reasoning",List.of(model("groq",true),model("openrouter",true),model("cloudflare",true)),"active",2-slots.availablePermits(),"last",Map.copyOf(diagnostics));
  }
  static List<Integer> validated(String value,int n){
    if(value==null || value.length()>120 || !value.matches("\\s*\\[\\s*\\d{1,2}(?:\\s*,\\s*\\d{1,2})*\\s*]\\s*"))
      throw new IllegalArgumentException();
    var order=Arrays.stream(value.replaceAll("[\\[\\]\\s]","").split(",")).map(Integer::parseInt).toList();
    if(order.size()!=n || new HashSet<>(order).size()!=n || order.stream().anyMatch(i->i>=n))
      throw new IllegalArgumentException();
    return order;
  }
  List<Integer> call(Model model,Prompts task,Prompts.Evidence input) throws Exception {
    return validated(complete(model,task,input.payload(),384),input.rows().size());
  }
  String complete(Model model,Prompts task,String data,int tokens) throws Exception {
    Map<String,Object> payload=new HashMap<>();
    payload.put("model",model.model);
    payload.put("messages",List.of(Map.of("role","system","content",task.instruction),
        Map.of("role","user","content",data)));
    payload.put("temperature",0);
    payload.put("max_tokens",tokens);
    if(model.name.equals("openrouter"))
      payload.put("provider",Map.of("zdr",true,"data_collection","deny","allow_fallbacks",false,
          "max_price",Map.of("prompt",0,"completion",0,"request",0)));
    var request=HttpRequest.newBuilder(URI.create(model.endpoint.replace("{account}",env.getProperty("MORIARTY_CLOUDFLARE_ACCOUNT","")))).timeout(Duration.ofSeconds(4))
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
      return json.readTree(bytes).at("/choices/0/message/content").asString("");
    }
  }
  // Prefer the configured route, then adapt to a slow or unreliable last response.
  List<String> route(boolean preferGroq){
    var names=new ArrayList<>(preferGroq?List.of("groq","openrouter"):List.of("openrouter","groq"));
    if(model("cloudflare").ready()) names.add("cloudflare");
    names.sort(Comparator.comparingInt(name->{
      var health=diagnostics.get(name);
      return health==null?0:!health.outcome().startsWith("Valid")?2:health.latencyMs()>2500?1:0;
    }));
    return names;
  }
  Result order(long id,Prompts task,Prompts.Evidence input){
    return run(id,task,input,input.rows().size(),false);
  }
  static String prose(tools.jackson.databind.JsonNode node,int limit){
    String text=node.asString("").strip();
    if(!node.isString() || text.isEmpty() || text.length()>limit ||
        text.matches("(?is).*(https?[:/]|www[.]|@|[<>]|[\\p{Cc}\\p{Cf}]|[a-z0-9-]+[.](com|org|net)\\b).*"))
      throw new IllegalArgumentException();
    return text;
  }
  Result advice(String raw,int n){
    if(raw.length()>4000 || !raw.strip().endsWith("}"))throw new IllegalArgumentException();
    var response=json.reader().with(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(raw);
    var notes=response.path("notes");
    if(!response.isObject() || response.size()!=3 || !notes.isArray() || notes.size()!=n)throw new IllegalArgumentException();
    var reasons=new ArrayList<String>();
    for(var note:notes)reasons.add(prose(note,180));
    return new Result(validated(response.path("order").toString(),n),true,prose(response.path("answer"),420),List.copyOf(reasons));
  }
  Result explain(long id,Prompts task,String question,List<?> evidence){
    int n=evidence.size();
    var fallback=new Result(IntStream.range(0,n).boxed().toList(),false);
    if(n<1 || n>12)return fallback;
    try{
      var data=json.writeValueAsString(Map.of("version",task.version,"question",question,"slots",evidence));
      if(data.length()>14000 || data.matches("(?is).*(https?://|www[.]|@|bearer |password[=:]|api[_ -]?key|[a-z0-9_-]{45,}).*"))return fallback;
      return run(id,task,new Brief(data,n),n,task.investigation() || task==Prompts.COMPARE || task==Prompts.TASTE || n>3);
    }catch(RuntimeException ex){return fallback;}
  }
  private Result run(long id,Prompts task,Object input,int n,boolean deep){
    var baseline=new Result(IntStream.range(0,n).boxed().toList(),false);
    long epoch=generation.get(), readerEpoch=readerVersion.getOrDefault(id,0L);
    // Do not retain raw questions or reader evidence as keys.
    Object fingerprint=input;
    if(input instanceof Brief brief){
      try{fingerprint=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
          .digest(brief.data.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
      catch(java.security.NoSuchAlgorithmException unavailable){return baseline;}
    }
    var cacheKey=new Key(id,task,fingerprint);
    var cached=recent.getIfPresent(cacheKey);
    if(cached!=null)return cached;
    var controls=policy.controls();
    long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(7);
    for(String name:route(controls.preferGroq())){
      var m=model(name,deep);
      if(!m.ready || m.retryAt!=null && m.retryAt.isAfter(Instant.now()) || !active.add(name))continue;
      if(!slots.tryAcquire()){active.remove(name);break;}
      boolean launched=false;
      try{
        if(epoch!=generation.get() || readerEpoch!=readerVersion.getOrDefault(id,0L))break;
        if(System.nanoTime()>=deadline || !policy.reserve(id,name,task))continue;
        long started=System.nanoTime();
        var pending=new FutureTask<>(()->input instanceof Brief brief?
            advice(complete(m,task,brief.data,1000),brief.count):
            new Result(call(m,task,(Prompts.Evidence)input),true));
        synchronized(this){
          if(epoch!=generation.get() || readerEpoch!=readerVersion.getOrDefault(id,0L))break;
          running.put(pending,id);
          Thread.startVirtualThread(()->{try{pending.run();}finally{running.remove(pending);slots.release();active.remove(name);}});
        }
        launched=true;
        try{
          var result=pending.get(Math.min(TimeUnit.SECONDS.toNanos(4),deadline-System.nanoTime()),TimeUnit.NANOSECONDS);
          synchronized(this){
            if(epoch!=generation.get() || readerEpoch!=readerVersion.getOrDefault(id,0L))break;
            diagnostics.put(name,new Health(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started),input instanceof Brief?"Valid analysis":"Valid order"));
            var ranked=result;
            recent.put(cacheKey,ranked);
            return ranked;
          }
        }catch(InterruptedException stop){
          pending.cancel(true); Thread.currentThread().interrupt();break;
        }catch(ExecutionException|TimeoutException failed){
          pending.cancel(true);
          diagnostics.put(name,new Health(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started),
              failed instanceof TimeoutException?"Timed out":"Transport or validation failed"));
          retry.merge(name,Instant.now().plusSeconds(90),(a,b)->a.isAfter(b)?a:b);
        }
      }catch(RuntimeException unavailable){break;}
      finally{if(!launched){active.remove(name);slots.release();}}
    }
    return baseline;
  }
}
