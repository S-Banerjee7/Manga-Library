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
  private record Key(long actor,Prompts task,Object input,boolean lily){}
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
  static final ScopedValue<Boolean> TELEGRAM=ScopedValue.newInstance();
  static final ScopedValue<Boolean> LIBRARIAN=ScopedValue.newInstance();
  static final ScopedValue<Long> CALL=ScopedValue.newInstance();
  final Map<Long,int[]> tokens=new ConcurrentHashMap<>();
  Map<String,Boolean> keys(){
    return Map.of("groq",!key("groq").isBlank(),"openrouter",!key("openrouter").isBlank(),
      "cloudflare",!key("cloudflare").isBlank()&&env.getProperty("MORIARTY_CLOUDFLARE_ACCOUNT","").matches("[a-fA-F0-9]{32}"));
  }
  private static String endpoint(String provider){
    return switch(provider){
      case "groq" -> "https://api.groq.com/openai/v1/";
      case "openrouter" -> "https://openrouter.ai/api/v1/";
      case "cloudflare" -> "https://api.cloudflare.com/client/v4/accounts/{account}/ai/v1/";
      default -> throw new IllegalArgumentException();
    };
  }
  List<String> discover(String provider)throws Exception{
    if(!Boolean.TRUE.equals(keys().get(provider)))throw new IllegalArgumentException();
    String url=endpoint(provider).replace("{account}",env.getProperty("MORIARTY_CLOUDFLARE_ACCOUNT",""))+"models";
    if(provider.equals("cloudflare"))url=url.replace("/ai/v1/models","/ai/models/search?per_page=100");
    var req=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
      .header("Authorization","Bearer "+key(provider)).GET().build();
    var response=Client.HTTP.send(req,HttpResponse.BodyHandlers.ofInputStream());
    try(var input=response.body()){
      if(response.statusCode()!=200)throw new IllegalArgumentException();
      var data=json.readTree(input.readNBytes(3000000)).path(provider.equals("cloudflare")?"result":"data");
      if(!data.isArray())throw new IllegalArgumentException();
      var ids=new TreeSet<String>();
      for(var item:data){
        String id=item.path(provider.equals("cloudflare")?"name":"id").asString("");
        if(Registry.compatible(provider,id)&&(!provider.equals("openrouter")||
            (item.at("/pricing/prompt").asString("").equals("0")&&item.at("/pricing/completion").asString("").equals("0"))))ids.add(id);
      }
      return List.copyOf(ids);
    }
  }
  static int score(Registry.Route r,Prompts task,boolean deep,Governance.Options o){
    String wanted=task==Prompts.TASTE||task==Prompts.PICKS?"Taste":deep?"Reasoning":"Fast";
    if(o.intelligence().equals("Economy"))wanted="Fast";
    return r.priority()+(r.specialty().equals(wanted)?(o.intelligence().equals("Balanced")?12:30):r.specialty().equals("General")?6:0);
  }
  private int preference(Registry.Route route, Governance.Options options) {
    if(options.quota().equals("Static"))return 0;
    var last=diagnostics.get(route.provider()+"/"+route.model());
    if(last==null)return 0;
    int penalty=last.outcome().equals("Success")?(int)Math.min(9,last.latencyMs()/2000):16;
    return options.quota().equals("Hybrid")?-penalty/2:-penalty;
  }
  List<Model> candidates(Prompts task,boolean deep){
    var c=policy.controls();
    var o=policy.options();
    var keys=keys();
    retry.entrySet().removeIf(e->!e.getValue().isAfter(Instant.now()));
    return policy.routes().stream().filter(r->r.approved()&&r.enabled()&&!r.retired()&&Registry.compatible(r.provider(),r.model()))
      .filter(r->keys.get(r.provider())&&switch(r.provider()){case "groq"->c.groq();case "openrouter"->c.openrouter();default->true;})
      .sorted(Comparator.comparingInt((Registry.Route r)->score(r,task,deep,o)+preference(r,o)+(r.provider().equals(c.preferGroq()?"groq":"openrouter")?1:0)).reversed())
      .map(r->new Model(r.provider(),r.model(),endpoint(r.provider())+"chat/completions",true,
            retry.getOrDefault(r.provider(),retry.get(r.provider()+"/"+r.model())))).toList();
  }
  Map<String,Object> status(){
    return Map.of("models",candidates(Prompts.SEARCH,false),"reasoning",candidates(Prompts.MATCH,true),"active",2-slots.availablePermits(),"last",Map.copyOf(diagnostics));
  }
  String probe(long id,String provider,String model){
    var routes=candidates(Prompts.SEARCH,false).stream().filter(m->m.name.equals(provider)&&m.model.equals(model)).toList();
    if(routes.isEmpty())return "Blocked by settings or policy";
    var input=new Prompts.Evidence(Set.of(Prompts.Signal.FANTASY),List.of(Set.of(Prompts.Signal.DRAMA),Set.of(Prompts.Signal.FANTASY)));
    var before=diagnostics.get(provider+"/"+model);
    var result=dispatch(id,Prompts.SEARCH,input,2,false,routes,true);
    if(!result.assisted()){
      var after=diagnostics.get(provider+"/"+model);
      return after==null||after==before||after.outcome().equals("Success")?"Skipped · check availability, permissions and limits":after.outcome();
    }
    return result.order().equals(List.of(1,0))?"Passed":"Valid response, wrong selection";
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
  static String instruction(Prompts task){
    if(!LIBRARIAN.orElse(false)||task==Prompts.INTERPRET||!task.instruction.contains("JSON object"))return task.instruction;
    return task.instruction+" Speak as Lily, a warm, concise librarian. Use the reader’s language. Keep the required JSON structure.";
  }
  static long retrySeconds(HttpHeaders headers,Instant now){
    var raw=headers.firstValue("Retry-After").orElse("120").strip();
    try{return Math.clamp(Long.parseLong(raw),1L,86400L);}
    catch(NumberFormatException ignored){
      try{
        var when=ZonedDateTime.parse(raw,java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        return Math.clamp(Duration.between(now,when).getSeconds(),1L,86400L);
      }catch(java.time.DateTimeException invalid){return 120;}
    }
  }
  String complete(Model model,Prompts task,String data,int tokens) throws Exception {
    Map<String,Object> payload=new HashMap<>();
    payload.put("model",model.model);
    payload.put("messages",List.of(Map.of("role","system","content",instruction(task)),
        Map.of("role","user","content",data)));
    payload.put("temperature",0);
    payload.put("max_tokens",tokens);
    if(model.name.equals("openrouter"))
      payload.put("provider",Map.of("zdr",true,"data_collection","deny","allow_fallbacks",false,
          "max_price",Map.of("prompt",0,"completion",0,"request",0)));
    var request=HttpRequest.newBuilder(URI.create(model.endpoint.replace("{account}",env.getProperty("MORIARTY_CLOUDFLARE_ACCOUNT","")))).timeout(Duration.ofSeconds(task.investigation()?35:task==Prompts.SEARCH?7:15))
        .header("Content-Type","application/json").header("Authorization","Bearer "+key(model.name))
        .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build();
    var response=Client.HTTP.send(request,HttpResponse.BodyHandlers.ofInputStream());
    try(var stream=response.body()){
      if(response.statusCode()!=200){
        long delay=retrySeconds(response.headers(),Instant.now());
        int code=response.statusCode();
        String bucket=code==401||code==403||code==429?model.name:model.name+"/"+model.model;
        retry.put(bucket,Instant.now().plusSeconds(Math.max(1,Math.min(delay,86400))));
        throw new Failure(switch(code){case 401->"Authentication";case 403->"Permission";case 404->"Model unavailable";case 429->"Rate limited";case 400,422->"Unsupported request";default->"Provider unavailable";});
      }
      var bytes=stream.readNBytes(16385);
      if(bytes.length>16384)throw new IllegalStateException();
      var body=json.readTree(bytes);
      if(CALL.isBound()&&body.at("/usage/prompt_tokens").isNumber()&&body.at("/usage/completion_tokens").isNumber())
        this.tokens.put(CALL.get(),new int[]{body.at("/usage/prompt_tokens").asInt(),body.at("/usage/completion_tokens").asInt()});
      return body.at("/choices/0/message/content").asString("");
    }
  }
  static final class Failure extends RuntimeException { Failure(String status){super(status);} }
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
    try{return dispatch(id,task,input,n,deep,candidates(task,deep),false);}
    catch(RuntimeException unavailable){return new Result(IntStream.range(0,n).boxed().toList(),false);}
  }
  private Result dispatch(long id,Prompts task,Object input,int n,boolean deep,List<Model> routes,boolean probe){
    var baseline=new Result(IntStream.range(0,n).boxed().toList(),false);
    long epoch=generation.get(), readerEpoch=readerVersion.getOrDefault(id,0L);
    // Do not retain raw questions or reader evidence as keys.
    Object fingerprint=input;
    if(input instanceof Brief brief){
      try{fingerprint=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
          .digest(brief.data.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
      catch(java.security.NoSuchAlgorithmException unavailable){return baseline;}
    }
    boolean lily=LIBRARIAN.orElse(false);
    var cacheKey=new Key(id,task,fingerprint,lily);
    var cached=recent.getIfPresent(cacheKey);
    if(!probe&&cached!=null)return cached;
    int seconds=task.investigation()?45:deep?25:task==Prompts.SEARCH?8:18;
    long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds);
    String channel=probe?"Test":TELEGRAM.orElse(false)?"Telegram":"Website";
    // Give independent providers a chance before trying another model in the same pool.
    var pools=new HashSet<String>();
    var ordered=new ArrayList<Model>();
    var alternates=new ArrayList<Model>();
    for(var route:routes)(pools.add(route.name)?ordered:alternates).add(route);
    ordered.addAll(alternates);
    int attempts=0;
    for(var m:ordered){
      String name=m.name;
      if(attempts>=3)break;
      if(retry.getOrDefault(name,Instant.MIN).isAfter(Instant.now()))continue;
      if(m.retryAt!=null&&m.retryAt.isAfter(Instant.now())||!active.add(name))continue;
      if(!slots.tryAcquire()){active.remove(name);break;}
      boolean launched=false;
      long callId=0,started=System.nanoTime();
      String outcome="Interrupted";
      try{
        if(epoch!=generation.get()||readerEpoch!=readerVersion.getOrDefault(id,0L)||started>=deadline)break;
        callId=policy.begin(id,name,task,m.model,channel);
        if(callId==0)continue;
        attempts++;
        final long token=callId;
        var pending=new FutureTask<>(()->ScopedValue.where(CALL,token).where(LIBRARIAN,lily).call(()->input instanceof Brief brief?
            advice(complete(m,task,brief.data,1500),brief.count):
            new Result(call(m,task,(Prompts.Evidence)input),true)));
        synchronized(this){
          if(epoch!=generation.get()||readerEpoch!=readerVersion.getOrDefault(id,0L))break;
          running.put(pending,id);
          Thread.startVirtualThread(()->{try{pending.run();}finally{running.remove(pending);slots.release();active.remove(name);}});
        }
        launched=true;
        try{
          var result=pending.get(Math.min(TimeUnit.SECONDS.toNanos(task.investigation()?34:deep?17:12),deadline-System.nanoTime()),TimeUnit.NANOSECONDS);
          synchronized(this){
            if(epoch!=generation.get()||readerEpoch!=readerVersion.getOrDefault(id,0L))break;
            outcome="Success";
            if(!probe)recent.put(cacheKey,result);
            return result;
          }
        }catch(InterruptedException stop){pending.cancel(true);Thread.currentThread().interrupt();break;}
        catch(ExecutionException|TimeoutException failed){
          pending.cancel(true);
          outcome=failed.getCause() instanceof Failure error?error.getMessage():
            failed instanceof TimeoutException?"Timed out":"Transport or validation failed";
          retry.merge(name+"/"+m.model,Instant.now().plusSeconds(90),(a,b)->a.isAfter(b)?a:b);
        }
      }finally{
        if(!launched){slots.release();active.remove(name);}
        if(callId>0){
          long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started);
          diagnostics.put(name+"/"+m.model,new Health(elapsed,outcome));
          policy.finish(callId,outcome,elapsed,tokens.remove(callId));
        }
      }
    }
    return baseline;
  }
}
