package com.designgen.application.ai;

import java.util.List;

/**
 * Input to {@link ProductMatchingService#prepareContext} - replaces the bare {@code presetSlug}
 * parameter so the Hybrid RAG semantic ranking (see {@code ProductEmbeddingConfig}) has the
 * actual generation session's context to embed as a query, not just the preset. All fields
 * beyond {@code presetSlug} come straight off {@code DesignState} (already populated before this
 * is built - nothing new to compute), threaded through {@code ImageGenerationTool.setPresetSlug}
 * from {@code ReActNode.apply}.
 */
public record ProductMatchingQuery(
        String presetSlug,
        String style,
        String mood,
        String customPrompt,
        List<String> colorPalette,
        String roomType) {
}
