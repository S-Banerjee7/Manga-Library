package com.mangavault.telegram;

import static com.mangavault.telegram.TelegramBot.message;
import com.mangavault.moriarty.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
class LilyFiles {
  final LilyCapabilities features;
  final TelegramGateway gateway;
  final LilyDesk desk;
  final Router router;
  final Governance policy;
  private final java.util.concurrent.Semaphore capacity=new java.util.concurrent.Semaphore(1);
  record Input(String file,long size,String type,String question){}
  static Input identify(JsonNode message){
    var photos=message.path("photo");
    var photo=photos.isArray()&&photos.size()>0;
    var node=photo?photos.get(photos.size()-1):message.path("document");
    if(!node.isObject())return null;
    String type=photo?"Image":switch(node.path("mime_type").asString("")){
      case "application/pdf" -> "PDF";
      case "text/plain","text/markdown","text/csv" -> "Documents";
      case "image/jpeg","image/png" -> "Image";
      default -> "Unsupported";
    };
    return new Input(node.path("file_id").asString(""),node.path("file_size").asLong(0),type,message.path("caption").asString("").strip());
  }
  boolean same(LilyDesk.Key k){return k.equals(desk.key(k.owner(),k.chat()));}
  boolean external(long id){
    var s=policy.state(id,false,true);
    return s.global()&&s.guide()&&s.personal()&&s.enabled()&&s.external();
  }
  Map<String,Object> review(LilyDesk.Key k,Input input){
    long chat=k.chat(),owner=k.owner();
    if(input.size>AttachmentReader.LIMIT||input.type.equals("Unsupported")||input.question.length()>500)
      return message(chat,"Try a PNG, JPEG, PDF or short text file up to 4 MB with a short caption.");
    boolean picture=input.type.equals("Image"), scan=features.allows("OCR");
    String kind=picture?(scan&&input.question.isBlank()||!features.allows("Vision")?"OCR":"Vision"):input.type;
    if(!features.allows(kind))return message(chat,"This file reader is off or unavailable. Send the title and chapter as text.");
    if(!capacity.tryAcquire())return message(chat,"I’m finishing another file. Try again shortly.");
    try{
      if(!same(k))return Map.of();
      byte[] data=gateway.download(input.file);
      byte[] png=picture?AttachmentReader.image(data):null;
      String text=picture?AttachmentReader.ocr(png):kind.equals("PDF")?AttachmentReader.pdf(data,scan):AttachmentReader.text(data);
      if(!same(k)||!features.allows(kind)||kind.equals("PDF")&&scan&&!features.allows("OCR"))return message(chat,"File settings changed. Please try again.");
      boolean visual=kind.equals("Vision");
      if(!visual){
        var notes=text.lines().filter(x->!x.isBlank()).limit(26).map(LilyNotes::parse).filter(Objects::nonNull).toList();
        if(!notes.isEmpty()&&input.question.isBlank())return desk.preview(owner,chat,notes);
      }
      if(visual||!kind.equals("OCR")&&external(owner)&&!text.isBlank()){
        String q=input.question.isBlank()?"Summarize the reading evidence. Return visible title and chapter pairs as Title Ch. 5, one pair per line.":input.question;
        String excerpt=text.substring(0,Math.min(text.length(),6000));
        if(!EvidencePolicy.safe(q)||!EvidencePolicy.safe(text))return message(chat,"Please crop out account information and send only the reading details.");
        if(external(owner)&&features.allows(kind)&&same(k)){
          String answer=router.inspect(owner,q,visual?"Reading image":excerpt,visual?png:null,input.question.isBlank());
          if(!same(k)||!features.allows(kind))return Map.of();
          if(!answer.isBlank()){
            var pairs=answer.lines().map(LilyNotes::parse).filter(Objects::nonNull).toList();
            if(input.question.isBlank()&&!pairs.isEmpty())return desk.preview(owner,chat,pairs);
            return message(chat,answer);
          }
        }
        features.event(kind,null,"Analysis unavailable");
        if(visual)return message(chat,"Image analysis is unavailable. Send a title and chapter as text.");
      }
      if(text.isBlank()){
        features.event(kind,null,"No readable text");
        return message(chat,"I couldn’t read this file. Try a clearer scan or send the title and chapter.");
      }
      return message(chat,"Text excerpt · "+(kind.equals("OCR")?"OCR":"Summary unavailable")+"\n"+text.substring(0,Math.min(text.length(),1200)));
    }catch(Exception|LinkageError failure){
      features.event(kind,null,"File check failed");
      return message(chat,"I couldn’t process this file. Try a smaller file or send the title and chapter.");
    }finally{capacity.release();}
  }
}
