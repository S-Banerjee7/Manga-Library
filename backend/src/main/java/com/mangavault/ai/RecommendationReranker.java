package com.mangavault.ai;

import java.util.List;

/** Optional local adapter. The caller must reject unknown IDs and preserve baseline on failure. */
public interface RecommendationReranker {
  List<Long> rank(List<Long> candidateIds, List<String> interests);
}
