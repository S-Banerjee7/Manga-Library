package com.mangavault.recovery;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import tools.jackson.databind.ObjectMapper;

final class BackupLedger {
  static final int KEEP=5;
  static final String FILE="recovery-history.json.mva";
  static final ObjectMapper JSON=new ObjectMapper();
  static class Point {
    public String id=UUID.randomUUID().toString(),actor,origin,status="running",reason="",sha="",rev="";
    public long created=System.currentTimeMillis(),duration,original,size,expired;
    public String filename="snapshot-"+created+"-"+id+".sql.mva";
  }
  final byte[] key;
  final RecoveryStore store;
  final List<Point> history=new ArrayList<>();
  private String version;
  boolean committed;
  BackupLedger(RecoveryStore store,byte[] key)throws Exception {
    this.store=store;this.key=key;
    Path temp=Files.createTempFile("ledger-",".mva");
    try {
      version=store.get(FILE,temp);
      if(version!=null){
        var data=new ByteArrayOutputStream();
        try(var in=Files.newInputStream(temp)){VaultArchive.decode(in,data,key);}
        history.addAll(Arrays.asList(JSON.readValue(data.toByteArray(),Point[].class)));
      }
    } finally {Files.deleteIfExists(temp);}
  }
  void persist()throws Exception {
    Path temp=Files.createTempFile("ledger-",".mva");
    try {
      try(var out=VaultArchive.encode(Files.newOutputStream(temp),key)){out.write(JSON.writeValueAsBytes(history));}
      version=store.put(FILE,temp,version);
    } finally {Files.deleteIfExists(temp);}
  }
  static String hash(Path path)throws Exception{
    var md=MessageDigest.getInstance("SHA-256");
    try(var in=new DigestInputStream(Files.newInputStream(path),md)){in.transferTo(OutputStream.nullOutputStream());}
    return HexFormat.of().formatHex(md.digest());
  }
  void verify(Point p,Path temp)throws Exception {
    if(!p.rev.equals(store.get(p.filename,temp)) || !hash(temp).equals(p.sha)) throw new IOException("Remote digest mismatch");
    try(var in=Files.newInputStream(temp)){
      if(VaultArchive.decode(in,OutputStream.nullOutputStream(),key)!=p.original)throw new IOException("Invalid length");
    }
  }
  List<Point> available(){return history.stream().filter(p->p.status.equals("verified")).toList();}
  void publish(Point p,Path file,java.util.function.Consumer<String> stage)throws Exception {
    committed=false;
    p.size=Files.size(file);p.sha=hash(file);
    stage.accept("Uploading encrypted copy");
    p.rev=store.put(p.filename,file,null);
    stage.accept("Checking remote copy");
    verify(p,file);
    p.duration=System.currentTimeMillis()-p.created;
    p.status="verified";
    persist();
    committed=true;
    // Never delete before durable publication. Failure here leaves extra copies.
    try {
      var valid=available();
      if(valid.size()>KEEP) {
        stage.accept("Checking retained copies");
        for(int i=1;i<KEEP;i++)verify(valid.get(i),file);
        for(int i=valid.size()-1;i>=KEEP;i--){
          Point old=valid.get(i);
          store.remove(old.filename,old.rev);
          old.status="expired";old.expired=System.currentTimeMillis();
          persist();
        }
      }
    } catch(Exception e) {
      p.reason="Retention incomplete. Check the private folder before the next backup.";
      try{persist();}catch(Exception ignored){/* last committed index still includes the new backup */}
    }
  }
}
