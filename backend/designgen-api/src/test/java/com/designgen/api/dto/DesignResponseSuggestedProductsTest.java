package com.designgen.api.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.api.dto.response.DesignResponse;
import com.designgen.api.dto.response.SuggestedProduct;
import com.designgen.application.graph.DesignState;

@DisplayName("DesignResponse - suggested products and the visibleInImage mark")
class DesignResponseSuggestedProductsTest {

    @Test
    @DisplayName("visibleInImage is passed through in the order of the list; unmarked (older) products get null")
    void visibleInImagePassedThrough() {
        DesignState state = DesignState.initial("t1", "u1", "uploads/room.jpg");
        state.setProducts(List.of(
                Map.of("productId", "a", "name", "Диван", "visibleInImage", true),
                Map.of("productId", "c", "name", "Лампа"),
                Map.of("productId", "b", "name", "Кресло", "visibleInImage", false)));

        List<SuggestedProduct> products = DesignResponse.from(state).getSuggestedProducts();

        assertThat(products).extracting(SuggestedProduct::getProductId).containsExactly("a", "c", "b");
        assertThat(products).extracting(SuggestedProduct::getVisibleInImage).containsExactly(true, null, false);
    }
}
