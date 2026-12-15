package com.mangavault.ai;

public interface EmbeddingProvider {
  float[] embed(String licensedText);
}
