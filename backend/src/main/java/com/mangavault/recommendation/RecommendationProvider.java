package com.mangavault.recommendation;

import java.util.*;

public interface RecommendationProvider {
  List<Map<String, Object>> recommend(long owner);
  List<Map<String, Object>> batch(long owner, String format, List<Long> seen);
}
