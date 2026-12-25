package com.designgen.application.tools;

/** Result of {@link ProductService#backfillImages()} - re-runnable, only touches external-URL rows. */
public record ProductImageBackfillResult(int migrated, int failed) {

    public int total() {
        return migrated + failed;
    }
}
