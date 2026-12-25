package com.designgen.domain.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.Product;

public interface ProductRepository extends JpaRepository<Product, Long> {

  Optional<Product> findByProductId(String productId);

  List<Product> findByCategoryAndInStockTrue(String category);

  List<Product> findByStyleAndInStockTrue(String style);

  /** Best-selling in-stock products of a style and category that have a photo (pass a page sorted by popularity). */
  List<Product> findByStyleAndCategoryAndInStockTrueAndImageUrlIsNotNull(
      String style, String category, Pageable pageable);

  List<Product> findByCategoryAndInStockTrueAndImageUrlIsNotNull(String category, Pageable pageable);

  List<Product> findByCategoryAndStyle(String category, String style);

  Page<Product> findAll(Pageable pageable);

  List<Product> findByInStockTrue();

  /**
   * Native, not JPQL: this database's default collation is {@code C} (byte-order, ASCII-only
   * case folding), under which Postgres's own {@code LOWER()}/{@code ILIKE} silently no-op on
   * Cyrillic - {@code LOWER('Лофт')} returns {@code 'Лофт'} unchanged, so a JPQL
   * {@code LOWER(...) LIKE LOWER(...)} search for a lowercase-typed query against
   * capitalized Russian product names always matched zero rows. {@code COLLATE "und-x-icu"}
   * (Postgres's built-in Unicode-root ICU collation, no server/database locale change required)
   * makes case folding Unicode-aware instead of relying on the OS locale. See the equivalent fix
   * on {@code PresetRepository.searchByKeyword}.
   */
  @Query(value = "SELECT * FROM designgen.product p WHERE p.in_stock = true AND ("
          + "LOWER(p.name COLLATE \"und-x-icu\") LIKE LOWER(CONCAT('%', :keyword, '%') COLLATE \"und-x-icu\") OR "
          + "LOWER(p.description COLLATE \"und-x-icu\") LIKE LOWER(CONCAT('%', :keyword, '%') COLLATE \"und-x-icu\") OR "
          + "LOWER(p.category COLLATE \"und-x-icu\") LIKE LOWER(CONCAT('%', :keyword, '%') COLLATE \"und-x-icu\") OR "
          + "LOWER(p.style COLLATE \"und-x-icu\") LIKE LOWER(CONCAT('%', :keyword, '%') COLLATE \"und-x-icu\"))",
      nativeQuery = true)
  List<Product> searchByKeyword(@Param("keyword") String keyword);

  @Query("SELECT p FROM Product p WHERE p.inStock = true ORDER BY p.popularity DESC")
  List<Product> findMostPopular(Pageable pageable);

  List<Product> findByPriceBetween(BigDecimal min, BigDecimal max);

  List<Product> findByColor(String color);

  List<Product> findByMaterial(String material);

  @Query(
      "SELECT p FROM Product p WHERE "
          + "(:category IS NULL OR p.category = :category) AND "
          + "(:style IS NULL OR p.style = :style) AND "
          + "(:color IS NULL OR p.color = :color) AND "
          + "(:minPrice IS NULL OR p.price >= :minPrice) AND "
          + "(:maxPrice IS NULL OR p.price <= :maxPrice) AND "
          + "p.inStock = true")
  List<Product> findByFilters(
      @Param("category") String category,
      @Param("style") String style,
      @Param("color") String color,
      @Param("minPrice") BigDecimal minPrice,
      @Param("maxPrice") BigDecimal maxPrice);

  @Modifying
  @Transactional
  @Query("UPDATE Product p SET p.relevanceScore = :score WHERE p.productId = :productId")
  void updateRelevance(@Param("productId") String productId, @Param("score") Double score);

  @Query(value = """
      SELECT p.* FROM designgen.product p
      WHERE p.style = :style
        AND p.in_stock = true
        AND p.image_url IS NOT NULL
        AND p.category IN ('sofa', 'armchair', 'table', 'bed', 'chair', 'cabinet', 'shelf')
      ORDER BY p.popularity DESC
      LIMIT :limit
      """, nativeQuery = true)
  List<Product> findAnchorProductsByStyle(
      @Param("style") String style,
      @Param("limit") int limit);

  @Query(value = """
      SELECT p.* FROM designgen.product p
      WHERE p.style = (
          SELECT dp.style FROM designgen.design_preset dp
          WHERE dp.slug = :presetSlug
      )
        AND p.in_stock = true
        AND p.image_url IS NOT NULL
        AND p.category IN ('sofa', 'armchair', 'table', 'bed', 'chair', 'cabinet', 'shelf')
      ORDER BY p.popularity DESC
      LIMIT :limit
      """, nativeQuery = true)
  List<Product> findAnchorProductsForPreset(
      @Param("presetSlug") String presetSlug,
      @Param("limit") int limit);

  @Query(value = """
      SELECT p.* FROM designgen.product p
      WHERE p.style = (
          SELECT dp.style FROM designgen.design_preset dp
          WHERE dp.slug = :presetSlug
      )
        AND p.in_stock = true
        AND (:excludeIds IS NULL OR p.product_id NOT IN (:excludeIds))
        AND p.category IN ('decor', 'lighting', 'textile', 'rug', 'cushion', 'art', 'plant', 'curtain')
      ORDER BY p.popularity DESC
      LIMIT :limit
      """, nativeQuery = true)
  List<Product> findContextProductsForPreset(
      @Param("presetSlug") String presetSlug,
      @Param("excludeIds") List<String> excludeIds,
      @Param("limit") int limit);

  @Query(value = """
      SELECT DISTINCT p.* FROM designgen.product p
      WHERE p.style IN (
          SELECT DISTINCT dp.style FROM designgen.design_preset dp
          WHERE dp.category_group = (
              SELECT dp2.category_group FROM designgen.design_preset dp2
              WHERE dp2.slug = :presetSlug AND dp2.category_group IS NOT NULL
          )
      )
        AND p.in_stock = true
        AND p.image_url IS NOT NULL
        AND p.category IN ('sofa', 'armchair', 'table', 'bed', 'chair', 'cabinet', 'shelf')
      ORDER BY p.popularity DESC
      LIMIT :limit
      """, nativeQuery = true)
  List<Product> findAnchorProductsByCategoryGroup(
      @Param("presetSlug") String presetSlug,
      @Param("limit") int limit);

  @Query(value = """
      SELECT DISTINCT p.* FROM designgen.product p
      WHERE p.style IN (
          SELECT DISTINCT dp.style FROM designgen.design_preset dp
          WHERE dp.category_group = (
              SELECT dp2.category_group FROM designgen.design_preset dp2
              WHERE dp2.slug = :presetSlug AND dp2.category_group IS NOT NULL
          )
      )
        AND p.in_stock = true
        AND (:excludeIds IS NULL OR p.product_id NOT IN (:excludeIds))
        AND p.category IN ('decor', 'lighting', 'textile', 'rug', 'cushion', 'art', 'plant', 'curtain')
      ORDER BY p.popularity DESC
      LIMIT :limit
      """, nativeQuery = true)
  List<Product> findContextProductsByCategoryGroup(
      @Param("presetSlug") String presetSlug,
      @Param("excludeIds") List<String> excludeIds,
      @Param("limit") int limit);
}
