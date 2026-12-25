package com.designgen.application.service;

/** Result of {@link ProductEmbeddingService#indexAll()} - re-runnable, upserts by deterministic id. */
public record ProductEmbeddingBackfillResult(int indexed, int failed) {

    public int total() {
        return indexed + failed;
    }
}
