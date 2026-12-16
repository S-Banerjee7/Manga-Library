package com.mangavault.metadata;

import java.util.*;

public interface MetadataProvider {
  record Comic(
      long id,
      String title,
      String aliases,
      String format,
      String genres,
      String tags,
      String authors,
      String artists,
      String summary,
      String cover,
      String url,
      Integer year,
      String publication,
      Double community,
      Integer total,
      String muId) {}

  record BrowsePage(List<Comic> items, boolean more) {}

  List<Comic> search(String q);

  Comic get(long id);

  boolean enabled();
}
