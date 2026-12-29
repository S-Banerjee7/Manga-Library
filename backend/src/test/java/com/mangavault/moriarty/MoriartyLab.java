package com.mangavault.moriarty;

import com.mangavault.recommendation.RecommendationProvider;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.file.StandardOpenOption.*;

/** Isolated experiment. No Spring beans, tokens, production schema or network transports. */
final class MoriartyLab {
  enum Pricing { VERIFIED_FREE, UNKNOWN, PAID }
  enum Work { INTERACTIVE, BACKGROUND }
  record Model(String provider, String name, Pricing pricing, boolean local, boolean enabled,
               boolean rerank, int daily) {
    Model {
      if (!provider.matches("[a-z0-9-]{1,48}") || !name.matches("[a-z0-9-]{1,48}") || daily<1)
        throw new IllegalArgumentException("Invalid model");
      Objects.requireNonNull(pricing);
    }
  }
  record Policy(boolean enabled, int perProvider, int perReader, int daily, int reserved,
                int timeoutMillis, List<Model> order) {
    Policy {
      order=List.copyOf(order);
      if(perProvider<1 || perReader<1 || daily<1 || reserved<0 || reserved>daily ||
          timeoutMillis<1 || timeoutMillis>2000 || order.size()>8)
        throw new IllegalArgumentException("Invalid limits");
      var keys=new HashSet<String>();
      for(var model:order) if(!keys.add(model.provider+"/"+model.name))
        throw new IllegalArgumentException("Duplicate model");
    }
  }
  record Reader(long id, boolean personalized, boolean allowExternal) {
    Reader { if(id<=0)throw new IllegalArgumentException("Require a signed-in reader"); }
  }
  // Adapter sees ephemeral slots and bounded categorical features only.
  record Candidate(int slot, String format) {}
  interface Adapter { List<Integer> order(Model model,List<Candidate> items) throws Exception; }
  static final class Session {
    private final long reader;
    private final List<Map<String,Object>> snapshot;
    private Session(long reader,List<Map<String,Object>> items){
      this.reader=reader;
      this.snapshot=items.stream().map(item->Collections.unmodifiableMap(new HashMap<>(item))).toList();
    }
    List<Map<String,Object>> page(long actor,int start,int size){
      if(actor!=reader)throw new SecurityException();
      if(start<0||size<1||size>50)throw new IllegalArgumentException();
      return snapshot.stream().skip(start).limit(size).toList();
    }
  }

  /** Durable, conservative call reservations. Only synthetic IDs in this private lab directory. */
  record Budget(Path directory,Clock clock) {
    boolean take(Policy policy,Model model,Reader reader,Work work) throws IOException {
      synchronized(Budget.class){
        try(var channel=FileChannel.open(directory.resolve("quota.lock"),CREATE,WRITE);
            var lock=channel.lock()){
          var file=directory.resolve(LocalDate.now(clock.withZone(ZoneOffset.UTC))+".properties");
          var p=new Properties();
          if(Files.exists(file)){
            try(var in=Files.newInputStream(file)){p.load(in);}
            if(!p.containsKey("calls"))throw new IOException("Unreadable ledger");
          }
          var limits=new LinkedHashMap<String,Integer>();
          limits.put("calls",policy.daily);
          limits.put("p."+model.provider,policy.perProvider);
          limits.put("m."+model.provider+"."+model.name,model.daily);
          limits.put("r."+reader.id,policy.perReader);
          limits.put(work.name(),work==Work.BACKGROUND?policy.daily-policy.reserved:policy.daily);
          for(var entry:limits.entrySet()){
            int n=Integer.parseInt(p.getProperty(entry.getKey(),"0"));
            if(n<0||n>=entry.getValue())return false;
            p.setProperty(entry.getKey(),Integer.toString(n+1));
          }
          Path temp=Files.createTempFile(directory,"usage",".tmp");
          try{
            try(var out=new FileOutputStream(temp.toFile())){
              p.store(out,null);
              out.getFD().sync();
            }
            Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
          }finally{Files.deleteIfExists(temp);}
          return true;
        }
      }
    }
  }
  private final Policy policy;
  private final Budget budget;
  private final Map<String,Adapter> adapters;
  private final ConcurrentMap<String,Instant> retryAfter=new ConcurrentHashMap<>();
  private final Semaphore slots=new Semaphore(2);
  MoriartyLab(Policy policy,Budget budget,Map<String,Adapter> adapters){
    this.policy=policy;
    this.budget=budget;
    this.adapters=Map.copyOf(adapters);
  }

  Session begin(Reader actor,Work work,RecommendationProvider baseline,String format,List<Long> seen){
    var rows=List.copyOf(baseline.batch(actor.id,format,List.copyOf(seen)));
    var fallback=new Session(actor.id,rows);
    if(!policy.enabled || !actor.personalized || rows.size()<2 || rows.size()>100)return fallback;
    var inputs=new ArrayList<Candidate>();
    for(var row:rows){
      String f=Objects.toString(row.get("format"),"");
      inputs.add(new Candidate(inputs.size(),Set.of("novel","manga","manhwa","manhua").contains(f)?f:"other"));
    }
    var payload=List.copyOf(inputs);
    long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(policy.timeoutMillis);
    for(var model:policy.order){
      var adapter=adapters.get(model.provider);
      if(!model.enabled || !model.rerank || model.pricing!=Pricing.VERIFIED_FREE || adapter==null ||
          !model.local && !actor.allowExternal ||
          retryAfter.getOrDefault(model.provider,Instant.MIN).isAfter(budget.clock.instant()))continue;
      if(System.nanoTime()>=deadline || !slots.tryAcquire())break;
      try{
        if(!budget.take(policy,model,actor,work)){slots.release();continue;}
      }catch(IOException|RuntimeException unavailable){slots.release();break;}
      // Release the capacity only after the adapter actually exits, even on cancellation.
      var task=new FutureTask<List<Integer>>(() -> List.copyOf(adapter.order(model,payload)));
      Thread.startVirtualThread(()->{try{task.run();}finally{slots.release();}});
      try{
        var order=task.get(Math.max(0,deadline-System.nanoTime()),TimeUnit.NANOSECONDS);
        if(order.size()==rows.size() && new HashSet<>(order).size()==rows.size() &&
            order.stream().allMatch(i->i>=0&&i<rows.size()))
          return new Session(actor.id,order.stream().map(rows::get).toList());
      }catch(InterruptedException stop){
        task.cancel(true);Thread.currentThread().interrupt();break;
      }catch(ExecutionException|TimeoutException failed){task.cancel(true);}
      retryAfter.put(model.provider,budget.clock.instant().plusSeconds(60));
    }
    return fallback;
  }
}
