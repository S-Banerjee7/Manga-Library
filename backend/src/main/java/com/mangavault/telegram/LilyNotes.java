package com.mangavault.telegram;

import com.mangavault.importer.Parser;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.regex.*;

record LilyNotes(String title,String label) {
  static final String LABEL="([0-9]{1,18}(?:\\.[0-9]{1,12})?[a-zA-Z]?)";
  static final Pattern PREFIX=Pattern.compile("(?i)^\\[\\s*(?:ch(?:apter)?\\.?\\s*)?"+LABEL+"\\s*\\]\\s*(?:\\[\\w+\\]\\s*)?(.+)");
  static final Pattern WITH_TITLE=Pattern.compile("(?is)^(.{1,500}?)\\s*(?:\\[|\\b)ch(?:apter)?s?\\.?\\s*[:#-]?\\s*"+LABEL+"(?![\\d.\\p{L}])");
  static final Pattern SIMPLE=Pattern.compile("^(.+)\\s+"+LABEL+"$");
  static String clean(String text) {
    return Parser.clean(text.replaceAll("(?i)\\.pdf$","").replaceAll("(?i)\\[?@\\w+\\]?","")
        .replaceAll("^[^\\p{L}\\p{N}#]+|[^\\p{L}\\p{N})]+$",""));
  }
  static LilyNotes parse(String text) {
    String normal=Normalizer.normalize(text,Normalizer.Form.NFKC)
        .replaceAll("(?i)https?://\\S+","").replaceAll("(?i)\\.pdf$","").strip();
    // Some channels use phonetic small capitals that NFKC leaves unchanged.
    normal=normal.replace('ᴄ','C').replace('ʜ','H').replace('ᴀ','A').replace('ᴘ','P')
        .replace('ᴛ','T').replace('ᴇ','E').replace('ʀ','R').replace('ꜱ','S')
        .replaceAll("[\\p{Cf}\\uFE0F]","").strip();
    String first=normal.lines().findFirst().orElse("");
    var prefix=PREFIX.matcher(first);
    if(prefix.matches()) return of(prefix.group(2),prefix.group(1));
    var labeled=WITH_TITLE.matcher(normal);
    if(labeled.find()) {
      var title=Arrays.stream(labeled.group(1).split("\\R")).map(LilyNotes::clean)
          .filter(line->!line.isEmpty()).findFirst().orElse("");
      return of(title,labeled.group(2));
    }
    var plain=SIMPLE.matcher(Parser.clean(normal));
    return plain.matches()?of(plain.group(1),plain.group(2)):null;
  }
  static LilyNotes of(String raw,String value) {
    String title=clean(raw);
    return title.isEmpty()?null:new LilyNotes(title,value.replaceFirst("^0+(?=[0-9])",""));
  }
}
