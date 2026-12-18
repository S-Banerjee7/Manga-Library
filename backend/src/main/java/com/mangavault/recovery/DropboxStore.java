package com.mangavault.recovery;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import tools.jackson.databind.ObjectMapper;
import static java.nio.charset.StandardCharsets.UTF_8;

/** One short-lived client per manual operation. Never surface provider error bodies. */
final class DropboxStore implements RecoveryStore {
  static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  static final ObjectMapper JSON=new ObjectMapper();
  final String token;
  static String enc(String s){return URLEncoder.encode(s,UTF_8);}
  DropboxStore(String app,String secret,String refresh)throws Exception {
    var req=HttpRequest.newBuilder(URI.create("https://api.dropboxapi.com/oauth2/token"))
        .timeout(Duration.ofSeconds(25)).header("Content-Type","application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString("grant_type=refresh_token&refresh_token="+enc(refresh)+
        "&client_id="+enc(app)+"&client_secret="+enc(secret))).build();
    var response=CLIENT.send(req,HttpResponse.BodyHandlers.ofString());
    if(response.statusCode()!=200) throw new IOException("Storage authorization failed");
    token=JSON.readTree(response.body()).path("access_token").asString("");
    if(token.isEmpty())throw new IOException("Missing authorization");
  }
  HttpRequest.Builder request(String api,String route){
    return HttpRequest.newBuilder(URI.create("https://"+api+".dropboxapi.com/2/files/"+route))
      .timeout(Duration.ofSeconds(150)).header("Authorization","Bearer "+token);
  }
  public String put(String name,Path path,String revision)throws Exception {
    Object mode=revision==null?"add":Map.of(".tag","update","update",revision);
    String arg=JSON.writeValueAsString(Map.of("path","/"+name,"mode",mode,"strict_conflict",true,"autorename",false,"mute",true));
    var req=request("content","upload").header("Dropbox-API-Arg",arg).header("Content-Type","application/octet-stream")
        .POST(HttpRequest.BodyPublishers.ofFile(path)).build();
    var response=CLIENT.send(req,HttpResponse.BodyHandlers.ofString());
    if(response.statusCode()!=200)throw new IOException("Storage write failed");
    return revision(response.body());
  }
  static String revision(String meta)throws Exception{
    String rev=JSON.readTree(meta).path("rev").asString("");
    if(rev.isBlank())throw new IOException("No revision");
    return rev;
  }
  public String get(String name,Path output)throws Exception {
    var req=request("content","download").header("Dropbox-API-Arg",JSON.writeValueAsString(Map.of("path","/"+name)))
        .POST(HttpRequest.BodyPublishers.noBody()).build();
    var response=CLIENT.send(req,HttpResponse.BodyHandlers.ofFile(output,StandardOpenOption.WRITE,StandardOpenOption.TRUNCATE_EXISTING));
    if(response.statusCode()==409 && Files.size(output)<16384 &&
        JSON.readTree(Files.readString(output)).path("error_summary").asString("").startsWith("path/not_found")) return null;
    if(response.statusCode()!=200 || Files.size(output)>VaultArchive.MAX)throw new IOException("Storage read failed");
    return revision(response.headers().firstValue("Dropbox-API-Result").orElseThrow());
  }
  public void remove(String name,String rev)throws Exception {
    var req=request("api","delete_v2").header("Content-Type","application/json")
        .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("path","/"+name,"parent_rev",rev)))).build();
    if(CLIENT.send(req,HttpResponse.BodyHandlers.discarding()).statusCode()!=200)throw new IOException("Could not expire old copy");
  }
}
interface RecoveryStore {
  String get(String name,Path output)throws Exception;
  String put(String name,Path input,String revision)throws Exception;
  void remove(String name,String revision)throws Exception;
}
