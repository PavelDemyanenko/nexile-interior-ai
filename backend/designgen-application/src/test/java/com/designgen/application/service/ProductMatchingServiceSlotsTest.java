package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Pageable;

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

@DisplayName("ProductMatchingService - room-aware selection by slot")
class ProductMatchingServiceSlotsTest {

    private static final ProductMatchingQuery QUERY =
            new ProductMatchingQuery("scandinavian-minimal", null, null, null, null, null);

    private ProductRepository products;
    private PresetRepository presets;
    private ProductMatchingService service;

    private static Product product(String id, String category) {
        return Product.builder().productId(id).name("Товар " + id).category(category).style("Скандинавский")
                .imageUrl("products/" + id + ".jpg").inStock(true).build();
    }

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        products = mock(ProductRepository.class);
        presets = mock(PresetRepository.class);
        ObjectProvider<VectorStore> noVectorStore = mock(ObjectProvider.class);
        when(noVectorStore.getIfAvailable()).thenReturn(null);
        DesignPreset preset = new DesignPreset();
        preset.setSlug("scandinavian-minimal");
        preset.setStyle("Скандинавский");
        when(presets.findBySlug("scandinavian-minimal")).thenReturn(Optional.of(preset));
        service = new ProductMatchingService(products, presets, noVectorStore,
                new SlotPlanner(List.of("sofa"), true, "medium"));
    }

    private static RoomAnalysis livingRoom() {
        return new RoomAnalysis("living_room", List.of(new RoomAnalysis.Window("left", "large")), List.of(),
                List.of(new RoomAnalysis.Item("sofa", "back", "large")),
                List.of(new RoomAnalysis.FloorZone("front-left", "medium")),
                List.of(new RoomAnalysis.WallSpace("back", "medium")), null);
    }

    @Test
    @DisplayName("one product per slot: replace/add become anchors, decor becomes context, the rest are recommended")
    void chosenPerSlot() {
        when(products.findByStyleAndCategoryAndInStockTrueAndImageUrlIsNotNull(eq("Скандинавский"), anyString(), any(Pageable.class)))
                .thenAnswer(i -> List.of(product("p-" + i.getArgument(1), i.getArgument(1))));

        HybridPromptContext ctx = service.prepareContext(QUERY, livingRoom());

        assertThat(ctx.anchorProducts()).extracting(Product::getCategory).containsExactly("sofa", "armchair");
        assertThat(ctx.contextProducts()).extracting(Product::getCategory).containsExactly("art", "lighting", "shelf");
        assertThat(ctx.recommendedProducts()).extracting(Product::getCategory).containsExactly("table", "chair");
        assertThat(ctx.roles().get("p-sofa")).isEqualTo(new SlotAssignment(RefRole.REPLACE, "sofa", null));
        assertThat(ctx.roles().get("p-armchair")).isEqualTo(new SlotAssignment(RefRole.ADD, "armchair", "front-left"));
        assertThat(ctx.roles().get("p-art").role()).isEqualTo(RefRole.DECOR);
        assertThat(ctx.roles().get("p-table").role()).isEqualTo(RefRole.RECOMMEND);
        assertThat(ctx.contextTextAddition()).contains("Товар p-art").doesNotContain("p-table");
    }

    @Test
    @DisplayName("a product already used for one slot is not picked again for another")
    void noDuplicates() {
        Product shared = product("shared", "art");
        when(products.findByStyleAndCategoryAndInStockTrueAndImageUrlIsNotNull(eq("Скандинавский"), anyString(), any(Pageable.class)))
                .thenAnswer(i -> "art".equals(i.getArgument(1)) || "lighting".equals(i.getArgument(1))
                        ? List.of(shared, product("p-" + i.getArgument(1), i.getArgument(1)))
                        : List.of(product("p-" + i.getArgument(1), i.getArgument(1))));

        HybridPromptContext ctx = service.prepareContext(QUERY, livingRoom());

        assertThat(ctx.contextProducts()).extracting(Product::getProductId).doesNotHaveDuplicates()
                .contains("shared");
    }

    @Test
    @DisplayName("when the preset's style has no product for a category, any style is used")
    void styleFallback() {
        when(products.findByStyleAndCategoryAndInStockTrueAndImageUrlIsNotNull(anyString(), anyString(), any(Pageable.class)))
                .thenReturn(List.of());
        when(products.findByCategoryAndInStockTrueAndImageUrlIsNotNull(anyString(), any(Pageable.class)))
                .thenAnswer(i -> List.of(product("any-" + i.getArgument(0), i.getArgument(0))));

        HybridPromptContext ctx = service.prepareContext(QUERY, livingRoom());

        assertThat(ctx.anchorProducts()).extracting(Product::getProductId).containsExactly("any-sofa", "any-armchair");
    }

    @Test
    @DisplayName("no analysis, or nothing found for any slot: the plain selection is used (no roles)")
    void fallsBackToPlainSelection() {
        HybridPromptContext none = service.prepareContext(QUERY, null);
        HybridPromptContext empty = service.prepareContext(QUERY, livingRoom());

        assertThat(none.roles()).isEmpty();
        assertThat(empty.roles()).isEmpty();
        assertThat(empty.recommendedProducts()).isEmpty();
    }
}
