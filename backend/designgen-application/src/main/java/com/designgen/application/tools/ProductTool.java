package com.designgen.application.tools;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.designgen.domain.model.Product;
import com.designgen.domain.repository.ProductRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProductTool {

    private final ProductRepository productRepository;
    private final ObjectMapper objectMapper;

    @Tool(description = """
            Находит мебель и декор, соответствующие стилю дизайна.
            Возвращает JSON-массив товаров с названием, категорией, ценой,
            наличием на складе и ссылкой для покупки.
            """)
    public String findProductsByStyle(String style) {
        log.info("Tool: findProductsByStyle style={}", style);
        try {
            List<Product> products = productRepository.findByStyleAndInStockTrue(style);
            if (products.isEmpty()) {
                products = productRepository.findMostPopular(PageRequest.of(0, 10));
            }
            return toJson(products);
        } catch (Exception e) {
            log.error("findProductsByStyle failed", e);
            return "Error finding products: " + e.getMessage();
        }
    }

    @Tool(description = """
            Находит товары по категории (например, 'мебель', 'освещение', 'декор', 'текстиль')
            и опционально по стилю. Возвращает JSON-массив товаров.
            """)
    public String findProductsByCategory(
            String category,
            @ToolParam(required = false) String style) {
        log.info("Tool: findProductsByCategory category={}, style={}", category, style);
        try {
            List<Product> products;
            if (style != null && !style.isBlank()) {
                products = productRepository.findByCategoryAndStyle(category, style);
            } else {
                products = productRepository.findByCategoryAndInStockTrue(category);
            }
            return toJson(products);
        } catch (Exception e) {
            log.error("findProductsByCategory failed", e);
            return "Error finding products: " + e.getMessage();
        }
    }

    @Tool(description = """
            Ищет товары по ключевым словам в названии, описании, стиле.
            Возвращает JSON-массив найденных товаров.
            """)
    public String searchProducts(String keyword) {
        log.info("Tool: searchProducts keyword={}", keyword);
        try {
            List<Product> products = productRepository.searchByKeyword(keyword);
            return toJson(products);
        } catch (Exception e) {
            log.error("searchProducts failed", e);
            return "Error searching products: " + e.getMessage();
        }
    }

    @Tool(description = """
            Находит товары в заданном ценовом диапазоне.
            Параметры minPrice и maxPrice — числа (в рублях).
            Возвращает JSON-массив товаров.
            """)
    public String findProductsByPrice(
            @ToolParam(required = false) BigDecimal minPrice,
            @ToolParam(required = false) BigDecimal maxPrice) {
        log.info("Tool: findProductsByPrice min={}, max={}", minPrice, maxPrice);
        try {
            BigDecimal min = minPrice != null ? minPrice : BigDecimal.ZERO;
            BigDecimal max = maxPrice != null ? maxPrice : new BigDecimal("99999999");
            List<Product> products = productRepository.findByPriceBetween(min, max);
            return toJson(products);
        } catch (Exception e) {
            log.error("findProductsByPrice failed", e);
            return "Error finding products by price: " + e.getMessage();
        }
    }

    private String toJson(List<Product> products) throws Exception {
        if (products.isEmpty()) {
            return "No products found";
        }
        return objectMapper.writeValueAsString(
                products.stream().map(Product::toJsonMap).collect(Collectors.toList()));
    }
}
