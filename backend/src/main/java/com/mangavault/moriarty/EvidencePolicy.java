package com.mangavault.moriarty;

import java.text.Normalizer;
import java.util.regex.Pattern;

/** Last check on the bounded content fields, before constructing a provider request. */
public final class EvidencePolicy {
  public enum Data { PUBLIC_CATALOGUE, READING, CONFIDENTIAL }
  private static final Pattern PRIVATE=Pattern.compile(
      "(?iu)@|https?[:/]|www[.]|\\b(?:password|passphrase|passwd|secret|credential|authorization|cookie|bearer|otp|api[ _-]?key|session[ _-]?id|telegram[ _-]?id|chat[ _-]?id|bot[ _-]?token|access[ _-]?token|refresh[ _-]?token|verification code|private key)\\b"+
      "|\\b(?:sk|ghp|github_pat|glpat|gsk)[-_][\\w-]{5,}|[a-z0-9_-]{40,}|\\b[0-9]{7,}\\b|\\b(?:owner|account|email|phone|user|telegram|recipient|chat)[_-]?(?:id|name)?[\"']?\\s*[:=]");
  public static Data classify(String content,Data declared){
    if(content==null||content.length()>16000)return Data.CONFIDENTIAL;
    String text=Normalizer.normalize(content,Normalizer.Form.NFKC).replaceAll("[\\p{Cf}]","");
    return PRIVATE.matcher(text).find()?Data.CONFIDENTIAL:declared;
  }
  public static boolean safe(String content){return classify(content,Data.READING)!=Data.CONFIDENTIAL;}
}
