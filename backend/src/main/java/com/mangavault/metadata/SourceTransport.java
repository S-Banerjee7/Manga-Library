package com.mangavault.metadata;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.*;

/** Fixed operator pins. No DNS lookup, proxy, cookies, redirect chain or ambient authentication. */
final class SourceTransport {
  static final int MAX=256*1024;
  static URI address(String raw) {
    URI uri=URI.create(raw);
    String host=uri.getHost();
    if(!"https".equals(uri.getScheme()) || host==null || !host.matches("[a-z0-9.-]+\\.[a-z]{2,63}")
        || uri.getPort()!=-1 || uri.getUserInfo()!=null || uri.getFragment()!=null
        || !host.equals(uri.getRawAuthority()) || raw.length()>1024 || !raw.equals(uri.toASCIIString())
        || !uri.normalize().equals(uri) || raw.matches("(?i).*%(00|0a|0d|2e|5c|2f).*")
        || host.matches(".*\\.(localhost|internal|local|home|arpa|lan|onion)"))
      throw new IllegalArgumentException("Use a public HTTPS endpoint without credentials or fragments.");
    return uri;
  }

  static InetAddress pin(String value) throws IOException {
    if(!value.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))throw new IOException();
    var ip=InetAddress.getByAddress(Arrays.stream(value.split("\\.")).map(Integer::valueOf)
        .collect(ByteArrayOutputStream::new,(out,n)->out.write(n),(a,b)->a.writeBytes(b.toByteArray())).toByteArray());
    byte[] bytes=ip.getAddress();
    int a=bytes[0]&255,b=bytes[1]&255;
    if(!value.equals(ip.getHostAddress()) || ip.isSiteLocalAddress() || ip.isLinkLocalAddress() ||
        ip.isLoopbackAddress() || a==0 || a>=224 || (a==100 && b>=64 && b<=127) ||
        (a==192 && (b==0 || b==88)) || (a==198 && (b==18 || b==19 || b==51)) ||
        (a==203 && b==0) || value.equals("168.63.129.16")) throw new IOException();
    return ip;
  }

  static String get(String key,URI uri,boolean authenticated) throws IOException {
    // Each source gets a distinct host, approved path and optional secret.
    String prefix="GLYPH_SOURCE_"+key.toUpperCase(Locale.ROOT)+"_";
    String root=System.getenv(prefix+"ROOT");
    String url=uri.toASCIIString();
    if(root==null || !root.endsWith("/") || !url.startsWith(root)
        || !uri.getHost().equals(address(root).getHost()) || uri.getRawPath().contains("%"))throw new IOException();
    String token=authenticated?System.getenv(prefix+"TOKEN"):"";
    if(authenticated && (token==null || !token.matches("[A-Za-z0-9._~+/-]{1,2048}=*")))throw new IOException();
    var ip=pin(Objects.toString(System.getenv(prefix+"IP"),""));
    try(var socket=new Socket(Proxy.NO_PROXY)){
      socket.connect(new InetSocketAddress(ip,443),2500);
      socket.setSoTimeout(3000);
      var factory=(SSLSocketFactory)SSLSocketFactory.getDefault();
      try(var tls=(SSLSocket)factory.createSocket(socket,uri.getHost(),443,true)){
        var params=tls.getSSLParameters();
        params.setEndpointIdentificationAlgorithm("HTTPS");
        params.setServerNames(List.of(new SNIHostName(uri.getHost())));
        tls.setSSLParameters(params);
        tls.setSoTimeout(3000);
        tls.startHandshake();
        var request="GET "+url.substring(("https://"+uri.getHost()).length())+" HTTP/1.0\r\nHost: "+
            uri.getHost()+"\r\nConnection: close\r\nAccept-Encoding: identity\r\nUser-Agent: Glypharyn/1\r\n"+
            (authenticated?"Authorization: Bearer "+token+"\r\n":"")+"\r\n";
        tls.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
        String body=response(tls.getInputStream());
        if(authenticated && body.contains(token)) throw new IOException();
        return body;
      }
    }
  }

  static String response(InputStream in) throws IOException {
    long start=System.nanoTime();
    var out=new ByteArrayOutputStream();
    byte[] buf=new byte[8192];
    for(int count;(count=in.read(buf))!=-1;){
      if(System.nanoTime()-start>6_000_000_000L || out.size()+count>MAX+8192) throw new IOException();
      out.write(buf,0,count);
    }
    String raw=out.toString(StandardCharsets.ISO_8859_1);
    int end=raw.indexOf("\r\n\r\n");
    if(end<0 || end>8192 || raw.length()-end-4>MAX)throw new IOException();
    String[] lines=raw.substring(0,end).toLowerCase(Locale.ROOT).split("\r\n");
    if(!lines[0].matches("http/1\\.[01] 200( .*)?"))throw new IOException();
    int length=-1;
    for(int i=1;i<lines.length;i++){
      String line=lines[i];
      if(!line.matches("[a-z0-9-]+:.*") || line.startsWith("transfer-encoding:") || line.startsWith("content-encoding:"))
        throw new IOException();
      if(line.startsWith("content-length:")){
        if(length!=-1) throw new IOException();
        length=Integer.parseInt(line.substring(15).strip());
      }
    }
    if(length!=raw.length()-end-4)throw new IOException();
    return new String(out.toByteArray(),end+4,length,StandardCharsets.UTF_8);
  }
}
