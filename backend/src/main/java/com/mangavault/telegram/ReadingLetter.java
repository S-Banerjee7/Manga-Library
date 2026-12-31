package com.mangavault.telegram;

import java.util.*;
import static com.mangavault.telegram.DeliveryPolicy.*;
import static org.springframework.web.util.HtmlUtils.htmlEscape;

final class ReadingLetter {
  record Theme(String subject,String intro,String brand,String color,String font,String logo,boolean compact,
               boolean progress,boolean next,boolean latest,boolean chapters) {
    void validate(){
      if(!color.matches("#[0-9A-Fa-f]{6}")||!Set.of("Arial","Georgia","Verdana").contains(font)||
         !Set.of("Glypharyn","Lily","None").contains(logo)||subject.isBlank()||subject.length()>90||
         brand.isBlank()||brand.length()>32||intro.length()>240||
         (intro+brand+subject).matches("(?s).*[\\p{Cntrl}<>].*"))throw invalid();
    }
  }
  static Theme defaults(Kind kind){
    return new Theme(kind.title,switch(kind){
      case Digest -> "Here’s what changed on your shelves.";
      case Threshold -> "You have a few chapters ready to read.";
      case Season,Series -> "Your saved reading progress hasn’t changed.";
      case Translation -> "New translated chapters are available.";
      case Alternate -> "Another source is available for this edition.";
      case Milestone -> "Here’s a moment worth celebrating.";
      case Reminder -> "Ready to pick up where you left off?";
      default -> "A new chapter is waiting.";
    },"Glypharyn","#583ca3","Arial","Glypharyn",false,true,true,true,true);
  }
  record Card(String title,String event,String progress,String next,String latest,String chapters){}
  record Letter(String subject,String plain,String html){}
  static String escape(String value){return htmlEscape(value,"UTF-8");}
  static void link(StringBuilder html,StringBuilder text,String url,String label,String accent){
    if(url==null||!url.startsWith("https://"))return;
    html.append("<a style='display:inline-block;margin:4px 10px 0 0;padding:10px 0;font-size:15px;color:")
      .append(accent).append("' href=\"").append(escape(url)).append("\">").append(label).append(" →</a> ");
    text.append("\n").append(label).append(" ").append(url);
  }
  static Letter render(String origin,Theme theme,List<Card> rows){
    theme.validate();
    var html=new StringBuilder("<!doctype html><html><head><meta name='viewport' content='width=device-width, initial-scale=1'></head>")
      .append("<body style='margin:0;background:#f4f3fa;color:#232037;font:16px/1.5 ").append(theme.font)
      .append(",sans-serif'><div style='max-width:550px;background:white;margin:auto;padding:18px;overflow-wrap:anywhere;border-top:5px solid ")
      .append(theme.color).append("'>");
    if(!theme.logo.equals("None"))html.append("<img width='32' height='32' alt='' style='vertical-align:middle;margin-right:8px' src='")
      .append(escape(origin)).append(theme.logo.equals("Lily")?"/lily.svg":"/icon.png").append("'>");
    html.append("<strong>").append(escape(theme.brand)).append("</strong><h1 style='font-size:22px;line-height:1.25;margin:18px 0 6px'>")
      .append(escape(theme.subject)).append("</h1>").append(escape(theme.intro));
    var text=new StringBuilder(theme.brand+"\n"+theme.subject+"\n"+theme.intro);
    for(Card row:rows){
      html.append("<div style='border-top:1px solid #dedde8;margin-top:16px;padding-top:").append(theme.compact?8:18)
          .append("px'><strong>").append(escape(row.title)).append("</strong><br>").append(escape(row.event));
      text.append("\n\n").append(row.title).append("\n").append(row.event);
      if(theme.progress&&!row.progress.isBlank()){
        html.append("<br>").append(escape(row.progress));
        text.append("\n").append(row.progress);
      }
      html.append("<br>");
      if(theme.next)link(html,text,row.next,"Read next",theme.color);
      if(theme.latest&&!Objects.equals(row.latest,theme.next&&row.next!=null?row.next:""))link(html,text,row.latest,"Latest chapter",theme.color);
      if(theme.chapters)link(html,text,row.chapters,"All chapters",theme.color);
      html.append("</div>");
    }
    html.append("<div style='margin-top:18px;border-top:1px solid #dedde8'>");
    link(html,text,origin+"/settings#delivery","Manage alerts",theme.color);
    return new Letter(theme.subject,text.toString(),html.append("</div></div></body></html>").toString());
  }
}
