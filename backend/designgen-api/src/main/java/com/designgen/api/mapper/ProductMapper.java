package com.designgen.api.mapper;

import org.springframework.stereotype.Component;

import com.designgen.api.dto.response.ProductResponse;
import com.designgen.domain.model.Product;

@Component
public class ProductMapper {

  public ProductResponse toResponse(Product product) {
    if (product == null) {
      return null;
    }

    return ProductResponse.builder()
        .productId(product.getProductId())
        .name(product.getName())
        .description(product.getDescription())
        .category(product.getCategory())
        .style(product.getStyle())
        .color(product.getColor())
        .material(product.getMaterial())
        .price(product.getPrice())
        .imageUrl(product.getImageUrl())
        .purchaseUrl(product.getPurchaseUrl())
        .relevanceScore(product.getRelevanceScore())
        .popularity(product.getPopularity())
        .inStock(product.getInStock())
        .createdAt(product.getCreatedAt())
        .build();
  }
}
