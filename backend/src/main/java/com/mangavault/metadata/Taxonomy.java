package com.mangavault.metadata;

import com.mangavault.importer.Parser;
import java.util.*;

public record Taxonomy(String genre, String tags) {
  public static Taxonomy from(String genres, String tags) {
    var terms = new LinkedHashMap<String, String>();
    for (String field :
        List.of(Objects.toString(genres, "").replace('_', ' '), Objects.toString(tags, ""))) {
      for (String raw : field.split(",")) {
        String name = Parser.clean(raw);
        if (!name.isEmpty() && name.equals(name.toLowerCase(Locale.ROOT)))
          name = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        if (!name.isEmpty()) terms.putIfAbsent(Parser.key(name), name);
      }
    }
    String genre = "";
    if (genres != null && !genres.isBlank() && !terms.isEmpty()) {
      String first = Parser.key(genres.replace('_', ' ').split(",", -1)[0]);
      boolean action =
          Arrays.stream(genres.split(",")).anyMatch(x -> Parser.key(x).equals("action"));
      genre = Objects.toString(terms.remove(action ? "action" : first), "");
    }
    return new Taxonomy(genre, String.join(", ", terms.values()));
  }
}
