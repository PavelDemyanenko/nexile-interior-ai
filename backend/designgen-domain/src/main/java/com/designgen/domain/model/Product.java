package com.designgen.domain.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "product", schema = "designgen")
public class Product {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotBlank
  @Column(nullable = false, unique = true, length = 50)
  private String productId;

  @NotBlank
  @Column(nullable = false, length = 200)
  private String name;

  @Column(columnDefinition = "TEXT")
  private String description;

  /**
   * Structured appearance description (shape, material/texture, color, legs/base, decorative
   * details, style context) written by looking at the product's photo - used as the source for
   * text-only image regeneration (see designgen/AGENTS.md "legal risk mitigation" calibration),
   * never fed back into {@link #toEmbeddingText()}/{@link #toJsonMap()} as of this field's
   * introduction - that's a deliberate follow-up decision, not an oversight.
   */
  @Column(columnDefinition = "TEXT")
  private String visualDescription;

  @NotBlank
  @Column(nullable = false, length = 50)
  private String category;

  @NotBlank
  @Column(nullable = false, length = 50)
  private String style;

  @Column(length = 50)
  private String color;

  @Column(length = 50)
  private String material;

  @PositiveOrZero
  @Builder.Default
  @Column(nullable = false)
  private BigDecimal price = BigDecimal.ZERO;

  @Column(length = 500)
  private String imageUrl;

  @Column(length = 500)
  private String purchaseUrl;

  @Builder.Default
  @Column(nullable = false)
  private Double relevanceScore = 0.0;

  @Builder.Default
  @Column(nullable = false)
  private Integer popularity = 0;

  @Builder.Default
  @Column(nullable = false)
  private Boolean inStock = true;

  @CreationTimestamp
  @Column(nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(nullable = false)
  private LocalDateTime updatedAt;

  public void incrementPopularity() {
    this.popularity = (this.popularity == null ? 0 : this.popularity) + 1;
  }

  /**
   * Text representation embedded for the Hybrid RAG product-matching upgrade
   * (ProductEmbeddingService) - a pure function (no I/O) so it's trivially unit-testable.
   * Deliberately skips price/stock/URLs - those don't carry semantic/style signal that a
   * similarity search over the generation session's own style/mood/customPrompt text should
   * match against.
   */
  public String toEmbeddingText() {
    StringBuilder sb = new StringBuilder();
    sb.append(name).append(". Категория: ").append(category).append(". Стиль: ").append(style).append(".");
    if (color != null && !color.isBlank()) {
      sb.append(" Цвет: ").append(color).append(".");
    }
    if (material != null && !material.isBlank()) {
      sb.append(" Материал: ").append(material).append(".");
    }
    if (description != null && !description.isBlank()) {
      sb.append(" ").append(description);
    }
    return sb.toString();
  }

  public Map<String, Object> toJsonMap() {
    Map<String, Object> json = new LinkedHashMap<>();
    json.put("productId", productId);
    json.put("name", name);
    json.put("description", description);
    json.put("category", category);
    json.put("style", style);
    json.put("color", color);
    json.put("material", material);
    json.put("price", price);
    json.put("imageUrl", imageUrl);
    json.put("purchaseUrl", purchaseUrl);
    json.put("inStock", inStock);
    return json;
  }
}
