package com.mangavault.telegram;

import com.mangavault.auth.Owner;
import com.mangavault.moriarty.*;
import java.io.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/admin/lily/features")
@RequiredArgsConstructor
class LilyCapabilities {
  final JdbcTemplate db;
  final Owner owner;
  final Router router;
  private final java.util.concurrent.Semaphore slots=new java.util.concurrent.Semaphore(1);
  record LilyFeatureChange(String capability,String action,long revision,boolean confirmed){}
  @GetMapping
  Object status(){
    var models=router.ready("Text");
    var visual=router.ready("Vision");
    var rows=db.queryForList("select capability,enabled,passed,tested,outcome,revision from lily_features order by field(capability,'Vision','Documents','PDF','OCR')");
    for(var row:rows){
      String k=row.get("capability").toString();
      row.put("formats",AttachmentReader.types.get(k));
      row.put("available",AttachmentReader.installedFor(k)&&(!k.equals("Vision")||!visual.isEmpty()));
      row.put("models",k.equals("Vision")?visual:k.equals("OCR")?List.of():models);
    }
    return Map.of("features",rows,"events",db.queryForList("select capability,outcome,created from lily_feature_events order by id desc limit 30"));
  }
  void event(String kind,Long actor,String outcome){
    db.update("delete from lily_feature_events where created<timestampadd(day,-45,utc_timestamp()) limit 50");
    db.update("insert into lily_feature_events(capability,actor,outcome) values(?,?,?)",kind,actor,outcome);
    if(actor!=null)db.update("insert into moderation_log(actor,action,subject) values(?,'Lily capability',?)",actor,kind+" · "+outcome);
  }
  static boolean localCheck(String kind)throws Exception{
    if(!AttachmentReader.installedFor(kind))return false;
    if(kind.equals("Documents"))return AttachmentReader.text("Orchard 42".getBytes()).equals("Orchard 42");
    if(kind.equals("PDF")){
      String body="BT /F1 16 Tf 30 90 Td (Orchard) Tj ET";
      var pdf=new StringBuilder("%PDF-1.4\n");var offsets=new ArrayList<Integer>();
      for(String part:List.of("<< /Type /Catalog /Pages 2 0 R >>","<< /Type /Pages /Count 1 /Kids [3 0 R] >>",
          "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 200] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
          "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
          "<< /Length "+body.length()+" >>\nstream\n"+body+"\nendstream")){
        offsets.add(pdf.length());pdf.append(offsets.size()+" 0 obj\n"+part+"\nendobj\n");
      }
      int end=pdf.length();
      pdf.append("xref\n0 6\n0000000000 65535 f \n");
      for(int n:offsets)pdf.append(String.format(Locale.ROOT,"%010d 00000 n \n",n));
      pdf.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n"+end+"\n%%EOF\n");
      return AttachmentReader.pdf(pdf.toString().getBytes(java.nio.charset.StandardCharsets.US_ASCII),false).contains("Orchard");
    }
    var image=new java.awt.image.BufferedImage(440,110,1);var g=image.createGraphics();
    g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,440,110);g.setColor(java.awt.Color.BLACK);
    g.setFont(new java.awt.Font("SansSerif",java.awt.Font.BOLD,46));g.drawString("ORCHARD 42",30,72);g.dispose();
    var out=new ByteArrayOutputStream();javax.imageio.ImageIO.write(image,"png",out);
    return AttachmentReader.ocr(AttachmentReader.image(out.toByteArray())).contains("42");
  }
  @PostMapping
  @Transactional
  void configure(@RequestBody LilyFeatureChange c){
    String k=c.capability;
    if(!c.confirmed||k==null||!AttachmentReader.types.containsKey(k)||!Set.of("Test","Enable","Disable").contains(c.action))
      throw new IllegalArgumentException("Confirm a valid change.");
    boolean available=AttachmentReader.installedFor(k)&&(!k.equals("Vision")||!router.ready("Vision").isEmpty());
    int affected;String result=c.action;
    if(c.action.equals("Test")){
      if(!slots.tryAcquire())throw new IllegalArgumentException("Another check is running.");
      boolean pass=false;
      try{pass=available&&localCheck(k);}catch(Exception|LinkageError unavailable){pass=false;}finally{slots.release();}
      result=pass?"Passed":available?"Local check failed":k.equals("Vision")?"Check the image route and local reader":"Reader unavailable";
      affected=db.update("update lily_features set enabled=enabled and ?,tested=utc_timestamp(),passed=?,outcome=?,revision=revision+1 where capability=? and revision=?",
          pass,pass,result,k,c.revision);
    }else{
      boolean enable=c.action.equals("Enable");
      if(enable&&!available)throw new IllegalArgumentException("Check availability first.");
      affected=db.update("update lily_features set enabled=?,revision=revision+1 where capability=? and revision=? and (passed or ?)",
          enable,k,c.revision,!enable);
      result=enable?"Enabled":"Disabled";
    }
    if(affected!=1)throw new IllegalStateException();
    event(k,owner.id(),result);
  }
  boolean allows(String k){
    return AttachmentReader.installedFor(k)&&Boolean.TRUE.equals(db.queryForObject("select enabled and passed from lily_features where capability=?",Boolean.class,k));
  }
}
