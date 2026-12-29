package com.mangavault.moriarty;

import java.util.*;

// Only enumerated evidence can cross the model boundary. Results are advisory orderings.
public enum Prompts {
  SEARCH("search.v1","Order candidate genre clusters by thematic relevance to the first line. Prefer central themes over incidental overlap."),
  PICKS("picks.v1","Order eligible suggestions by the requested themes. Preserve fit first and diversify closely related subgenres when equally relevant."),
  REVIEW("review.v1","Order edition checks by urgency for human investigation. Prioritize conflicting evidence, ambiguous editions and unusual numbering.");
  final String version, instruction;
  Prompts(String version,String job) {
    this.version=version;
    instruction=job+" Return only a JSON array of every zero-based candidate index once. No prose.";
  }
  enum Signal { ACTION, ADVENTURE, COMEDY, DRAMA, FANTASY, HORROR, MYSTERY, ROMANCE, THRILLER,
    HISTORICAL, SUPERNATURAL, PSYCHOLOGICAL, SPORTS, MURIM, MAGIC, SCHOOL, REINCARNATION, MARTIAL,
    KINGDOM, REGRESSION, SCIENCE, SLICE, MANGA, MANHWA, MANHUA, NOVEL,
    EXACT, SIMILAR, AMBIGUOUS, UNRESOLVED, CONFLICT, FRACTIONAL, SPECIAL, STANDARD }
  record Evidence(Set<Signal> focus, List<Set<Signal>> rows) {
    Evidence {
      if(rows.size()<2 || rows.size()>12)throw new IllegalArgumentException("Compare 2–12 items.");
      focus=Set.copyOf(focus);
      rows=rows.stream().map(Set::copyOf).toList();
    }
    String payload(){
      var text=new StringBuilder("Focus "+new TreeSet<>(focus));
      for(int i=0;i<rows.size();i++)text.append("\n").append(i).append(" ").append(new TreeSet<>(rows.get(i)));
      return text.toString();
    }
  }
  static Set<Signal> themes(String text) {
    Set<Signal> result=EnumSet.noneOf(Signal.class);
    for(String token:text.toUpperCase(Locale.ROOT).split("[^A-Z]+")){
      try{
        Signal s=Signal.valueOf(token);
        if(s.ordinal()<=Signal.NOVEL.ordinal())result.add(s);
      }catch(IllegalArgumentException ignored){}
    }
    return result;
  }
}
