package com.mangavault.telegram;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Only bounded, in-memory Telegram downloads reach this class. No remote filenames or URLs. */
final class AttachmentReader {
  static final int LIMIT=4*1024*1024;
  static final Map<String,String> types=Map.of("Vision","PNG, JPEG","Documents","TXT, CSV, Markdown",
      "PDF","PDF · first 5 pages","OCR","PNG, JPEG · scanned PDF with PDF enabled");
  static boolean installed(String path){return Files.isExecutable(Path.of("/usr/bin/"+path));}
  static boolean installedFor(String kind){
    return switch(kind){
      case "Documents" -> true;
      case "PDF" -> installed("pdftotext")&&installed("prlimit");
      case "OCR","Vision" -> installed("tesseract")&&installed("prlimit");
      default -> false;
    };
  }
  static String text(byte[] data)throws IOException{
    if(data.length>65536)throw new IOException();
    String s=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(data)).toString();
    if(s.indexOf(0)>=0)throw new IOException();
    return s.strip();
  }
  static byte[] image(byte[] data)throws IOException{
    if(data.length>LIMIT)throw new IOException();
    try(var input=new MemoryCacheImageInputStream(new ByteArrayInputStream(data))){
      var readers=ImageIO.getImageReaders(input);
      if(!readers.hasNext())throw new IOException();
      var r=readers.next();
      try{
        if(!Set.of("jpeg","png").contains(r.getFormatName().toLowerCase(Locale.ROOT)))throw new IOException();
        r.setInput(input,true,true);
        int w=r.getWidth(0),h=r.getHeight(0);
        if(w<8||h<8||w>6000||h>6000||(long)w*h>8000000L)throw new IOException();
        var param=r.getDefaultReadParam();
        int step=Math.ceilDiv(Math.max(w,h),1600);
        param.setSourceSubsampling(step,step,0,0);
        var source=r.read(0,param);
        var rgb=new java.awt.image.BufferedImage(source.getWidth(),source.getHeight(),1);
        var g=rgb.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,rgb.getWidth(),rgb.getHeight());
        g.drawImage(source,0,0,null);g.dispose();
        var out=new ByteArrayOutputStream();
        ImageIO.write(rgb,"png",out);
        if(out.size()>1500000)throw new IOException();
        return out.toByteArray();
      }finally{r.dispose();}
    }
  }
  static byte[] run(byte[] input,int max,String...args)throws Exception{
    var cmd=new ArrayList<>(List.of("/usr/bin/prlimit","--cpu=6","--as=268435456","--fsize=0","--"));
    cmd.addAll(List.of(args));
    var pb=new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD);
    pb.environment().clear();pb.environment().put("OMP_THREAD_LIMIT","1");
    Process proc=pb.start();
    try{
      var reader=new FutureTask<>(()->{try(var in=proc.getInputStream()){return in.readNBytes(max+1);}});
      var writer=new FutureTask<Void>(()->{try(var out=proc.getOutputStream()){out.write(input);}return null;});
      Thread.startVirtualThread(()->{reader.run();if(proc.isAlive()&&reader.isDone()){
        try{if(reader.get().length>max)proc.destroyForcibly();}catch(Exception ignored){proc.destroyForcibly();}
      }});
      Thread.startVirtualThread(writer);
      if(!proc.waitFor(9,TimeUnit.SECONDS)||proc.exitValue()!=0)throw new IOException();
      writer.get(1,TimeUnit.SECONDS);byte[] bytes=reader.get(1,TimeUnit.SECONDS);
      if(bytes.length>max)throw new IOException();
      return bytes;
    }finally{proc.destroyForcibly();}
  }
  static String ocr(byte[] png)throws Exception{
    return text(run(png,65536,"/usr/bin/tesseract","stdin","stdout","-l","eng","--psm","6"));
  }
  static String pdf(byte[] file,boolean scans)throws Exception{
    if(file.length>LIMIT||!new String(file,0,Math.min(file.length,5),StandardCharsets.US_ASCII).equals("%PDF-"))throw new IOException();
    var s=text(run(file,65536,"/usr/bin/pdftotext","-f","1","-l","5","-enc","UTF-8","-","-"));
    if(s.isBlank()&&scans&&installed("pdftoppm"))
      s=ocr(image(run(file,LIMIT,"/usr/bin/pdftoppm","-singlefile","-scale-to","1350","-png","-")));
    return s;
  }
}
