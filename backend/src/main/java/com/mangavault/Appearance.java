package com.mangavault;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController("backgroundController")
@RequiredArgsConstructor
class Appearance {
  final JdbcTemplate db;
  record Art(byte[] content,int x,int y,int shade){}
  static void validate(String surface,String variant){
    if(!Set.of("login","dashboard").contains(surface)||!Set.of("desktop","mobile").contains(variant))
      throw new IllegalArgumentException("Unknown background.");
  }
  @GetMapping("/api/background/{surface}/{variant}")
  Art background(@PathVariable String surface,@PathVariable String variant){
    validate(surface,variant);
    return fetch(surface,variant);
  }
  @GetMapping("/api/admin/background/{surface}/{variant}")
  Art previous(@PathVariable String surface,@PathVariable String variant){
    validate(surface,variant);
    return fetch(surface,variant+"-old");
  }
  private Art fetch(String surface,String variant){
    return db.query("select content,x,y,shade from background_art where surface=? and variant=?",
      (r,i)->new Art(r.getBytes(1),r.getInt(2),r.getInt(3),r.getInt(4)),surface,variant)
      .stream().findFirst().orElse(new Art(null,50,50,20));
  }
  @Transactional
  @PutMapping("/api/admin/background/{surface}/{variant}")
  void replace(@PathVariable String surface,@PathVariable String variant,@RequestBody Art image){
    validate(surface,variant);
    if(image.x<0||image.y<0||image.x>100||image.y>100||image.shade<0||image.shade>90)
      throw new IllegalArgumentException("Check the position and shade.");
    byte[] bytes=image.content;
    var old=fetch(surface,variant);
    if(bytes!=null&&!Arrays.equals(bytes,old.content)){
      bytes=normalize(bytes);
    }
    if(old.content!=null)store(surface,variant+"-old",old.content,old);
    if(bytes==null)db.update("delete from background_art where surface=? and variant=?",surface,variant);
    else store(surface,variant,bytes,image);
  }
  private void store(String surface,String variant,byte[] bytes,Art image){
    db.update("""
      insert into background_art(surface,variant,content,x,y,shade) values(?,?,?,?,?,?)
      on duplicate key update content=?,x=?,y=?,shade=?
      """,surface,variant,bytes,image.x,image.y,image.shade,bytes,image.x,image.y,image.shade);
  }
  // One bounded decode at a time. Only re-encoded pixels leave the server.
  static synchronized byte[] normalize(byte[] input){
    if(input.length>720000)throw new IllegalArgumentException("Choose a smaller image.");
    try(var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(input))){
      var decoder=ImageIO.getImageReadersByFormatName("jpeg").next();
      try{
        decoder.setInput(stream);
        int w=decoder.getWidth(0),h=decoder.getHeight(0);
        if(w<120||h<120||w>2560||h>2560||(long)w*h>4000000)throw new IOException();
        var rgb=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        var graphics=rgb.createGraphics();
        try{graphics.drawImage(decoder.read(0),0,0,null);}finally{graphics.dispose();}
        var out=new ByteArrayOutputStream();
        if(!ImageIO.write(rgb,"jpeg",out)||out.size()>720000)throw new IOException();
        return out.toByteArray();
      }finally{decoder.dispose();}
    }catch(IOException|RuntimeException invalid){throw new IllegalArgumentException("Choose a smaller, valid photo.");}
  }
}
