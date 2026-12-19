package com.mangavault.recovery;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Self-contained offline decoder. Run with java VaultArchive.java on Java 21+. */
public final class VaultArchive {
  static final int CHUNK=65536;
  static final long MAX=128L*1024*1024;
  static byte[] key(String encoded) {
    byte[] k=Base64.getDecoder().decode(encoded.strip());
    if(k.length!=32) throw new IllegalArgumentException("Expected a 32 byte recovery key");
    return k;
  }
  // Unique per-file subkey. Authenticate the sequence and an explicit final frame.
  static Cipher frame(byte[] key,byte[] salt,int seq,int mode) throws IOException {
    try {
      Mac mac=Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key,"HmacSHA256"));
      var c=Cipher.getInstance("AES/GCM/NoPadding");
      byte[] iv=java.nio.ByteBuffer.allocate(12).putLong(0).putInt(seq).array();
      c.init(mode,new SecretKeySpec(mac.doFinal(salt),"AES"),new GCMParameterSpec(128,iv));
      return c;
    } catch(GeneralSecurityException e) {throw new IOException("Cipher unavailable",e);}
  }
  static final class Frames extends OutputStream {
    final DataOutputStream out;
    final byte[] salt=new byte[32], key, buf=new byte[CHUNK];
    int pos,seq;
    long size;
    Frames(OutputStream out,byte[] key) throws IOException {
      this.out=new DataOutputStream(out);
      this.key=key;
      new SecureRandom().nextBytes(salt);
      this.out.writeInt(0x4d564101);
      this.out.write(salt);
    }
    public void write(int b)throws IOException {buf[pos++]=(byte)b;if(pos==CHUNK)emit();}
    public void write(byte[] bytes,int offset,int len)throws IOException {
      while(len>0){
        int n=Math.min(len,CHUNK-pos);
        System.arraycopy(bytes,offset,buf,pos,n);
        offset+=n;pos+=n;len-=n;
        if(pos==CHUNK)emit();
      }
    }
    void emit() throws IOException {
      size+=pos+20;
      if(size+36>MAX)throw new IOException("Archive size limit");
      try {
        out.writeInt(pos);
        out.write(frame(key,salt,seq++,Cipher.ENCRYPT_MODE).doFinal(buf,0,pos));
        pos=0;
      } catch(GeneralSecurityException e){throw new IOException(e);}
    }
    public void close()throws IOException {
      try {if(pos>0)emit();emit();} finally {out.close();}
    }
  }
  static OutputStream encode(OutputStream out,byte[] key)throws IOException {
    return new GZIPOutputStream(new Frames(out,key),32768);
  }
  static final class Reader extends InputStream {
    final DataInputStream in;
    final byte[] salt=new byte[32],key;
    byte[] bytes=new byte[0];
    int pos,seq;
    boolean done;
    Reader(InputStream stream,byte[] key)throws IOException {
      this.key=key;in=new DataInputStream(stream);
      if(in.readInt()!=0x4d564101)throw new IOException("Unknown archive version");
      in.readFully(salt);
    }
    public int read(byte[] target,int offset,int len)throws IOException {
      if(len==0)return 0;
      if(done)return -1;
      if(pos==bytes.length) {
        int n=in.readInt();
        if(n<0 || n>CHUNK || seq>MAX/CHUNK+1)throw new IOException("Invalid frame");
        byte[] sealed=new byte[n+16];in.readFully(sealed);
        try {bytes=frame(key,salt,seq++,Cipher.DECRYPT_MODE).doFinal(sealed);}
        catch(GeneralSecurityException e){throw new IOException("Wrong key or damaged archive",e);}
        pos=0;
        if(n==0){
          if(in.read()!=-1)throw new IOException("Trailing data");
          done=true;
          return -1;
        }
      }
      int n=Math.min(len,bytes.length-pos);
      System.arraycopy(bytes,pos,target,offset,n);pos+=n;
      return n;
    }
    public int read()throws IOException {byte[] one=new byte[1];return read(one,0,1)<0?-1:one[0]&255;}
  }
  static long decode(InputStream stream,OutputStream target,byte[] key)throws IOException {
    var frames=new Reader(stream,key);
    try(var zip=new GZIPInputStream(frames,32768)) {
      long n=zip.transferTo(target);
      if(frames.read()!=-1 || !frames.done)throw new IOException("Incomplete archive");
      return n;
    }
  }
  public static void main(String[] args)throws Exception {
    if(args.length==1 && args[0].equals("generate")){
      byte[] k=new byte[32];new SecureRandom().nextBytes(k);
      System.out.println(Base64.getEncoder().encodeToString(k));return;
    }
    if(args.length<1 || args.length>2 || System.console()==null)
      throw new IllegalArgumentException("Use a private terminal. Supply archive and optional new output file.");
    var k=key(new String(System.console().readPassword("Recovery key: ")));
    var file=Path.of(args[0]);
    MessageDigest hash=MessageDigest.getInstance("SHA-256");
    try(var in=new DigestInputStream(Files.newInputStream(file),hash)){
      System.out.println("Verified "+java.math.BigDecimal.valueOf(decode(in,OutputStream.nullOutputStream(),k),6).toPlainString()+" MB");
      System.out.println("Archive SHA-256 "+HexFormat.of().formatHex(hash.digest()));
    }
    if(args.length==2){
      var path=Path.of(args[1]);
      try(var in=Files.newInputStream(file);var out=Files.newOutputStream(path,StandardOpenOption.CREATE_NEW)){
        decode(in,out,k);
      }
    }
  }
}
