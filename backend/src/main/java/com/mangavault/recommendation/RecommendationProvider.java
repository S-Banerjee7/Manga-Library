package com.mangavault.recommendation;

import java.util.*;

public interface RecommendationProvider {
  List<Map<String, Object>> recommend(long owner);
}
