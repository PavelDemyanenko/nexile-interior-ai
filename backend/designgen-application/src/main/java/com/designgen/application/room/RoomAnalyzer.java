package com.designgen.application.room;

import java.util.Optional;

/**
 * Looks at a room photo and reports its geometry and contents. Fail-open: any failure (or too few consistent
 * answers) is an empty result and the generation simply runs without room knowledge.
 */
public interface RoomAnalyzer {

    /** Analysis of an uploaded photo, cached per storage path. */
    Optional<RoomAnalysis> analyzeStored(String storagePath);

    /** Analysis of raw image bytes (e.g. a generated picture); not cached. */
    Optional<RoomAnalysis> analyze(byte[] imageBytes);
}
