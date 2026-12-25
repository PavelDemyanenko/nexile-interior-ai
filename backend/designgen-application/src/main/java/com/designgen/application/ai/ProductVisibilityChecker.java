package com.designgen.application.ai;

import java.util.List;
import java.util.Map;

/**
 * Checks which of a design's products the finished picture really shows. The product list is built from the reference
 * photos sent to the image model, which treats them as guidance and may leave some out (e.g. an armchair that does not
 * fit the room) - and products that were never sent (suggestions) are not in the picture by definition. Nothing is
 * removed: every product stays in the offer and is only marked with {@link #VISIBLE_KEY}.
 */
public interface ProductVisibilityChecker {

    /** Key added to a product map: {@code true} when the picture shows it, {@code false} when it does not. */
    String VISIBLE_KEY = "visibleInImage";

    /**
     * @param generatedImagePath storage path of the generated picture
     * @param products product maps as produced by {@code Product.toJsonMap()}
     * @return the same products (as copies, in the same set) marked with {@link #VISIBLE_KEY} where a verdict exists,
     *     ordered visible first, then not judged, then not visible; on any failure the input list unchanged
     */
    List<Map<String, Object>> annotate(String generatedImagePath, List<Map<String, Object>> products);
}
