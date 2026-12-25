package com.designgen.infrastructure.vector;

import java.util.List;

public interface VectorDatabase {

    void insert(float[] embedding, String id, String metadata);

    List<SearchResult> search(float[] embedding, int limit);

    record SearchResult(String id, String metadata, double similarity) {}
}
