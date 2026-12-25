package com.designgen.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Product.toEmbeddingText unit tests")
class ProductTest {

    @Test
    @DisplayName("all fields present")
    void allFieldsPresent() {
        Product product = Product.builder()
                .name("Диван ЮНТА")
                .category("sofa")
                .style("Индустриальный")
                .color("черный")
                .material("экокожа")
                .description("Диван на металлическом каркасе")
                .build();

        assertThat(product.toEmbeddingText()).isEqualTo(
                "Диван ЮНТА. Категория: sofa. Стиль: Индустриальный. Цвет: черный. "
                        + "Материал: экокожа. Диван на металлическом каркасе");
    }

    @Test
    @DisplayName("missing color and material")
    void missingColorAndMaterial() {
        Product product = Product.builder()
                .name("Диван ЮНТА")
                .category("sofa")
                .style("Индустриальный")
                .description("Диван на металлическом каркасе")
                .build();

        assertThat(product.toEmbeddingText()).isEqualTo(
                "Диван ЮНТА. Категория: sofa. Стиль: Индустриальный. Диван на металлическом каркасе");
    }

    @Test
    @DisplayName("missing description")
    void missingDescription() {
        Product product = Product.builder()
                .name("Диван ЮНТА")
                .category("sofa")
                .style("Индустриальный")
                .color("черный")
                .build();

        assertThat(product.toEmbeddingText()).isEqualTo(
                "Диван ЮНТА. Категория: sofa. Стиль: Индустриальный. Цвет: черный.");
    }

    @Test
    @DisplayName("only required fields")
    void onlyRequiredFields() {
        Product product = Product.builder()
                .name("Диван ЮНТА")
                .category("sofa")
                .style("Индустриальный")
                .build();

        assertThat(product.toEmbeddingText())
                .isEqualTo("Диван ЮНТА. Категория: sofa. Стиль: Индустриальный.");
    }
}
