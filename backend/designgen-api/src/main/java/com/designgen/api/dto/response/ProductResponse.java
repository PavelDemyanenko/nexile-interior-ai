package com.designgen.api.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductResponse {

  private String productId;
  private String name;
  private String description;
  private String category;
  private String style;
  private String color;
  private String material;
  private BigDecimal price;
  private String imageUrl;
  private String purchaseUrl;
  private Double relevanceScore;
  private Integer popularity;
  private Boolean inStock;
  private LocalDateTime createdAt;
}
