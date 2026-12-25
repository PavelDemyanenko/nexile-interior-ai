package com.designgen.application.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.designgen.application.ai.HybridPromptContext;
import com.designgen.application.ai.ProductMatchingQuery;
import com.designgen.application.ai.RefRole;
import com.designgen.application.ai.SlotAssignment;
import com.designgen.application.room.RoomAnalysis;
import com.designgen.application.room.SlotPlanner;
import com.designgen.domain.model.DesignPreset;
import com.designgen.domain.model.Product;
import com.designgen.domain.repository.PresetRepository;
import com.designgen.domain.repository.ProductRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Hybrid Product RAG service — narrows the product catalog to the
 * preset's style (or {@code category_group}) before the AI generation
 * step, so the image model receives curated anchor products as
 * multimodal input and context products as text.
 *
 * <p>Selection is semantic-first: a {@link VectorStore} (if configured - see {@code
 * ProductEmbeddingConfig}, disabled by default) ranks candidates by similarity between the
 * generation session's own style/mood/customPrompt/colorPalette text ({@link
 * ProductMatchingQuery}) and each product's embedded description, filtered to the right
 * anchor/context categories. The pre-existing plain SQL category+style+popularity queries
 * ({@link ProductRepository}) remain a permanent, always-available fallback - used whenever the
 * vector store isn't configured, a search call fails, or it returns fewer candidates than
 * needed (never mixed with partial vector results, to keep the exclude-anchor-ids logic simple).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductMatchingService {

    private static final int ANCHOR_COUNT = 3;
    private static final int CONTEXT_COUNT = 5;

    private static final List<String> ANCHOR_CATEGORIES = List.of(
            "sofa", "armchair", "table", "bed", "chair", "cabinet", "shelf");
    private static final List<String> CONTEXT_CATEGORIES = List.of(
            "decor", "lighting", "textile", "rug", "cushion", "art", "plant", "curtain");

    private final ProductRepository productRepository;
    private final PresetRepository presetRepository;
    private final ObjectProvider<VectorStore> vectorStoreProvider;
    private final SlotPlanner slotPlanner;

    /**
     * Prepares the hybrid prompt context for the given generation session.
     *
     * <p>Deliberately NOT {@code @Cacheable} - the query now carries per-generation, per-user
     * fields ({@code customPrompt}, {@code colorPalette}), so caching by {@code presetSlug}
     * alone (as an earlier version of this class's own javadoc mistakenly still claimed, despite
     * no method actually being annotated) would silently leak one user's personalized selection
     * to every other user requesting the same preset.
     *
     * @param query the preset slug plus the generation session's style/mood/customPrompt/palette
     * @return a {@link HybridPromptContext} with anchor + context products
     * @throws IllegalArgumentException if the preset slug is not found
     */
    public HybridPromptContext prepareContext(ProductMatchingQuery query) {
        String presetSlug = query.presetSlug();
        DesignPreset preset = presetRepository.findBySlug(presetSlug)
                .orElseThrow(() -> new IllegalArgumentException("Preset not found: " + presetSlug));

        String nativeCategoryGroup = presetRepository.findCategoryGroupBySlug(presetSlug);
        log.info("Preparing hybrid product context for preset '{}' (style={}, categoryGroup={}, nativeCategoryGroup={}, id={})",
                presetSlug, preset.getStyle(), preset.getCategoryGroup(),
                nativeCategoryGroup, preset.getId());

        List<Product> anchors = findAnchorsSemantic(query, preset);
        if (anchors.isEmpty()) {
            anchors = findAnchors(presetSlug, preset);
        }
        List<String> anchorIds = anchors.stream()
                .map(Product::getProductId)
                .toList();

        List<Product> contexts = findContextsSemantic(query, preset, anchorIds);
        if (contexts.isEmpty()) {
            contexts = findContexts(presetSlug, preset, anchorIds);
        }

        String contextTextAddition = contexts.stream()
                .map(p -> p.getName() + " (" + p.getCategory()
                        + (p.getMaterial() != null ? ", " + p.getMaterial() : "")
                        + ")")
                .collect(Collectors.joining(", "));

        log.info("Hybrid context for '{}': {} anchors, {} contexts",
                presetSlug, anchors.size(), contexts.size());

        return new HybridPromptContext(anchors, contexts, contextTextAddition);
    }

    /**
     * Room-aware variant: with a room analysis the products are chosen per slot (see {@link SlotPlanner}) instead of
     * "three nearest anchors + five nearest context items". Falls back to {@link #prepareContext(ProductMatchingQuery)}
     * when there is no analysis or no slot could be filled.
     */
    public HybridPromptContext prepareContext(ProductMatchingQuery query, RoomAnalysis analysis) {
        if (analysis == null) {
            return prepareContext(query);
        }
        SlotPlanner.RefPlan plan = slotPlanner.plan(analysis);
        if (plan.slots().isEmpty()) {
            return prepareContext(query);
        }
        DesignPreset preset = presetRepository.findBySlug(query.presetSlug())
                .orElseThrow(() -> new IllegalArgumentException("Preset not found: " + query.presetSlug()));

        Set<String> chosen = new LinkedHashSet<>();
        Map<String, SlotAssignment> roles = new LinkedHashMap<>();
        List<Product> anchors = new ArrayList<>();
        List<Product> decor = new ArrayList<>();
        List<Product> recommended = new ArrayList<>();
        for (SlotPlanner.Slot slot : plan.slots()) {
            Optional<Product> product = pickForSlot(query, preset, slot.category(), chosen);
            if (product.isEmpty()) {
                continue;
            }
            Product p = product.get();
            chosen.add(p.getProductId());
            roles.put(p.getProductId(), new SlotAssignment(slot.role(), slot.category(), slot.zone()));
            switch (slot.role()) {
                case REPLACE, ADD -> anchors.add(p);
                case DECOR -> decor.add(p);
                case RECOMMEND -> recommended.add(p);
            }
        }
        if (anchors.isEmpty() && decor.isEmpty()) {
            log.info("Room-aware matching found nothing for preset '{}' - falling back to the plain selection",
                    query.presetSlug());
            return prepareContext(query);
        }
        String contextTextAddition = decor.stream()
                .map(p -> p.getName() + " (" + p.getCategory()
                        + (p.getMaterial() != null ? ", " + p.getMaterial() : "") + ")")
                .collect(Collectors.joining(", "));
        log.info("Room-aware context for '{}': {} anchors ({}), {} decor, {} recommended", query.presetSlug(),
                anchors.size(),
                roles.values().stream().filter(r -> r.role() == RefRole.REPLACE || r.role() == RefRole.ADD)
                        .map(r -> r.role() + ":" + r.category()).toList(),
                decor.size(), recommended.size());
        return new HybridPromptContext(anchors, decor, contextTextAddition, recommended, roles);
    }

    /** Best product of one category for this session: semantic first, then best-selling of the preset's style. */
    private Optional<Product> pickForSlot(ProductMatchingQuery query, DesignPreset preset, String category,
                                          Set<String> exclude) {
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore != null) {
            try {
                FilterExpressionBuilder b = new FilterExpressionBuilder();
                Filter.Expression filter = b.and(b.eq("category", category),
                        b.and(b.eq("inStock", true), b.eq("hasImage", true))).build();
                List<Document> hits = vectorStore.similaritySearch(SearchRequest.builder()
                        .query(buildQueryText(query, preset) + " " + category)
                        .topK(exclude.size() + 3)
                        .filterExpression(filter)
                        .build());
                Optional<Product> hit = resolveProducts(hits).stream()
                        .filter(p -> !exclude.contains(p.getProductId())).findFirst();
                if (hit.isPresent()) {
                    return hit;
                }
            } catch (Exception e) {
                log.warn("Semantic search for slot '{}' failed: {}", category, e.getMessage());
            }
        }
        Pageable page = PageRequest.of(0, exclude.size() + 3, Sort.by(Sort.Direction.DESC, "popularity"));
        List<Product> byStyle = preset.getStyle() == null ? List.of()
                : productRepository.findByStyleAndCategoryAndInStockTrueAndImageUrlIsNotNull(
                        preset.getStyle(), category, page);
        Optional<Product> first = firstUsable(byStyle, exclude);
        return first.isPresent() ? first
                : firstUsable(productRepository.findByCategoryAndInStockTrueAndImageUrlIsNotNull(category, page), exclude);
    }

    private static Optional<Product> firstUsable(List<Product> products, Set<String> exclude) {
        return products.stream()
                .filter(p -> !exclude.contains(p.getProductId()))
                .filter(p -> p.getImageUrl() != null && !p.getImageUrl().isBlank())
                .findFirst();
    }

    /**
     * {@code query}'s style/mood/colorPalette/roomType come off {@code DesignState}, which for a
     * fresh generation are only populated AFTER the AI's own response is parsed (see {@code
     * ReActNode.apply}, later than where {@code prepareContext} runs) - i.e. they're null at the
     * one call site that matters today (pre-generation anchor/context selection). Every field
     * here therefore falls back to the preset's own definition (always available immediately),
     * with {@code query.customPrompt()} as the one genuinely early, per-session personalizing
     * signal. The {@code query}-level fields are kept (not removed) since {@code DesignState}
     * rehydrated from a completed task (status lookups) does have them set, and nothing prevents
     * a future caller from having real pre-generation values for them.
     */
    private String buildQueryText(ProductMatchingQuery query, DesignPreset preset) {
        StringBuilder sb = new StringBuilder();
        String style = query.style() != null && !query.style().isBlank() ? query.style() : preset.getStyle();
        String mood = query.mood() != null && !query.mood().isBlank() ? query.mood() : preset.getMood();
        List<String> colorPalette = query.colorPalette() != null && !query.colorPalette().isEmpty()
                ? query.colorPalette() : preset.getColorPalette();

        sb.append("Интерьер в стиле ").append(style).append(".");
        if (mood != null && !mood.isBlank()) {
            sb.append(" Настроение: ").append(mood).append(".");
        }
        if (query.customPrompt() != null && !query.customPrompt().isBlank()) {
            sb.append(" ").append(query.customPrompt());
        }
        if (colorPalette != null && !colorPalette.isEmpty()) {
            sb.append(" Цветовая палитра: ").append(String.join(", ", colorPalette)).append(".");
        }
        return sb.toString();
    }

    /**
     * @return semantic anchor matches, or an empty list if the vector store isn't available, the
     *     search failed, or it returned fewer than {@link #ANCHOR_COUNT} - callers fall through
     *     entirely to {@link #findAnchors} in that case, never mixing partial results.
     */
    private List<Product> findAnchorsSemantic(ProductMatchingQuery query, DesignPreset preset) {
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            return List.of();
        }
        try {
            FilterExpressionBuilder b = new FilterExpressionBuilder();
            Filter.Expression filter = b.and(
                    b.in("category", ANCHOR_CATEGORIES.stream().map(c -> (Object) c).toList()),
                    b.and(b.eq("inStock", true), b.eq("hasImage", true))
            ).build();

            List<Document> hits = vectorStore.similaritySearch(SearchRequest.builder()
                    .query(buildQueryText(query, preset))
                    .topK(ANCHOR_COUNT)
                    .filterExpression(filter)
                    .build());

            List<Product> products = resolveProducts(hits);
            if (products.size() < ANCHOR_COUNT) {
                return List.of();
            }
            return products;
        } catch (Exception e) {
            log.warn("Semantic anchor search failed for preset '{}': {}", preset.getSlug(), e.getMessage());
            return List.of();
        }
    }

    /**
     * @return semantic context matches (excluding {@code anchorIds}), or an empty list on any
     *     failure/insufficient-availability - same all-or-nothing fallback contract as {@link
     *     #findAnchorsSemantic}.
     */
    private List<Product> findContextsSemantic(ProductMatchingQuery query, DesignPreset preset, List<String> anchorIds) {
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            return List.of();
        }
        try {
            FilterExpressionBuilder b = new FilterExpressionBuilder();
            Filter.Expression filter = b.and(
                    b.in("category", CONTEXT_CATEGORIES.stream().map(c -> (Object) c).toList()),
                    b.eq("inStock", true)
            ).build();

            // topK padded by anchors.size() - the vector store has no knowledge of which
            // products were already picked as anchors, so a few extra candidates are requested
            // and any overlap is excluded here, then trimmed back to CONTEXT_COUNT.
            List<Document> hits = vectorStore.similaritySearch(SearchRequest.builder()
                    .query(buildQueryText(query, preset))
                    .topK(CONTEXT_COUNT + anchorIds.size())
                    .filterExpression(filter)
                    .build());

            List<Product> products = resolveProducts(hits).stream()
                    .filter(p -> !anchorIds.contains(p.getProductId()))
                    .limit(CONTEXT_COUNT)
                    .toList();
            // Falls through entirely to SQL when short of CONTEXT_COUNT - see class javadoc on
            // why partial vector results are never mixed with SQL results.
            if (products.size() < CONTEXT_COUNT) {
                return List.of();
            }
            return products;
        } catch (Exception e) {
            log.warn("Semantic context search failed for preset '{}': {}", preset.getSlug(), e.getMessage());
            return List.of();
        }
    }

    /** Vector store hits carry only the embedded text + metadata - resolve back to full catalog rows. */
    private List<Product> resolveProducts(List<Document> hits) {
        return hits.stream()
                .map(doc -> (String) doc.getMetadata().get("productId"))
                .filter(id -> id != null && !id.isBlank())
                .map(productRepository::findByProductId)
                .filter(java.util.Optional::isPresent)
                .map(java.util.Optional::get)
                .toList();
    }

    private List<Product> findAnchors(String presetSlug, DesignPreset preset) {
        if (preset.getCategoryGroup() != null && !preset.getCategoryGroup().isBlank()) {
            List<Product> groupAnchors = productRepository
                    .findAnchorProductsByCategoryGroup(presetSlug, ANCHOR_COUNT);
            if (groupAnchors.size() >= ANCHOR_COUNT) {
                return groupAnchors;
            }
        }

        List<Product> presetAnchors = productRepository
                .findAnchorProductsForPreset(presetSlug, ANCHOR_COUNT);
        if (!presetAnchors.isEmpty()) {
            return presetAnchors;
        }

        log.warn("No anchor products found for preset '{}' (style={}), falling back to style-only",
                presetSlug, preset.getStyle());
        return productRepository.findByStyleAndInStockTrue(preset.getStyle())
                .stream()
                .filter(p -> p.getImageUrl() != null && !p.getImageUrl().isBlank())
                .filter(p -> ANCHOR_CATEGORIES.contains(p.getCategory().toLowerCase()))
                .limit(ANCHOR_COUNT)
                .toList();
    }

    private List<Product> findContexts(String presetSlug, DesignPreset preset,
                                        List<String> anchorIds) {
        if (preset.getCategoryGroup() != null && !preset.getCategoryGroup().isBlank()) {
            List<Product> groupContexts = productRepository
                    .findContextProductsByCategoryGroup(presetSlug, anchorIds, CONTEXT_COUNT);
            if (!groupContexts.isEmpty()) {
                return groupContexts;
            }
        }

        List<Product> presetContexts = productRepository
                .findContextProductsForPreset(presetSlug, anchorIds, CONTEXT_COUNT);
        if (!presetContexts.isEmpty()) {
            return presetContexts;
        }

        log.warn("No context products found for preset '{}' (style={}), returning empty list",
                presetSlug, preset.getStyle());
        return List.of();
    }
}
