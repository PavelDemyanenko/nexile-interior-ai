package com.designgen.application.ai;

import java.util.List;
import java.util.Map;

import com.designgen.domain.model.Product;

/**
 * Immutable context prepared by {@link com.designgen.application.service.ProductMatchingService} for the AI generation
 * gateway. Combines:
 * <ul>
 *   <li><b>Anchor products</b> - focus products with images, downloaded and passed as multimodal input to the image
 *       model alongside the room photo (with a room analysis: the piece to restyle in place and the piece to add).</li>
 *   <li><b>Context products</b> - supplementary items (decor, lighting, textiles, art) whose photos are sent too.</li>
 *   <li><b>Context text addition</b> - pre-formatted text listing the context products (name, category, material).</li>
 *   <li><b>Recommended products</b> - suggestions for the user whose photos are NOT sent to the image model
 *       (categories that did not fit into the room); empty without a room analysis.</li>
 *   <li><b>Roles</b> - product id to {@link SlotAssignment}, so the gateway can word each photo's caption by role;
 *       empty means the legacy anchor/context captions.</li>
 * </ul>
 */
public record HybridPromptContext(
        List<Product> anchorProducts,
        List<Product> contextProducts,
        String contextTextAddition,
        List<Product> recommendedProducts,
        Map<String, SlotAssignment> roles) {

    public HybridPromptContext {
        recommendedProducts = recommendedProducts != null ? recommendedProducts : List.of();
        roles = roles != null ? roles : Map.of();
    }

    /** Legacy shape: anchors and contexts only, no roles, no recommendations. */
    public HybridPromptContext(List<Product> anchorProducts, List<Product> contextProducts,
                               String contextTextAddition) {
        this(anchorProducts, contextProducts, contextTextAddition, List.of(), Map.of());
    }
}
