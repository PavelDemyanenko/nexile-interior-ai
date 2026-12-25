package com.designgen.domain.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.DesignPreset;

public interface PresetRepository extends JpaRepository<DesignPreset, Long> {

  Optional<DesignPreset> findBySlug(String slug);

  List<DesignPreset> findAllByActiveTrue();

  Page<DesignPreset> findAllByActiveTrue(Pageable pageable);

  List<DesignPreset> findByStyleAndActiveTrue(String style);

  @Query("SELECT p FROM DesignPreset p WHERE p.active = true ORDER BY (p.usageCount + p.priority) DESC")
  List<DesignPreset> findMostPopular(Pageable pageable);

  @Modifying
  @Transactional
  @Query("UPDATE DesignPreset p SET p.usageCount = p.usageCount + 1 WHERE p.slug = :slug")
  void incrementUsage(@Param("slug") String slug);

  /**
   * Native, not JPQL: this database's default collation is {@code C} (byte-order, ASCII-only
   * case folding), under which Postgres's own {@code LOWER()}/{@code ILIKE} silently no-op on
   * Cyrillic - {@code LOWER('Лофт')} returns {@code 'Лофт'} unchanged, so a JPQL
   * {@code LOWER(...) LIKE LOWER(...)} search for a lowercase-typed "лофт" against presets named
   * "Софт Лофт" always matched zero rows. {@code COLLATE "und-x-icu"} (Postgres's built-in
   * Unicode-root ICU collation, no server/database locale change required) makes case folding
   * Unicode-aware instead of relying on the OS locale.
   */
  @Query(value = "SELECT * FROM designgen.design_preset p WHERE p.active = true AND ("
          + "LOWER(p.name COLLATE \"und-x-icu\") LIKE LOWER(CONCAT('%', :keyword, '%') COLLATE \"und-x-icu\") OR "
          + "LOWER(p.description COLLATE \"und-x-icu\") LIKE LOWER(CONCAT('%', :keyword, '%') COLLATE \"und-x-icu\") OR "
          + "LOWER(p.style COLLATE \"und-x-icu\") LIKE LOWER(CONCAT('%', :keyword, '%') COLLATE \"und-x-icu\"))",
      nativeQuery = true)
  List<DesignPreset> searchByKeyword(@Param("keyword") String keyword);

  List<DesignPreset> findByRoomTypeAndActiveTrue(String roomType);

  List<DesignPreset> findByMoodAndActiveTrue(String mood);

  boolean existsBySlug(String slug);

  @Query(value = "SELECT category_group FROM designgen.design_preset WHERE slug = :slug", nativeQuery = true)
  String findCategoryGroupBySlug(@Param("slug") String slug);

  /** Scalar-only projection - see {@link #findPremiumBySlug}. */
  @Query("SELECT p.name FROM DesignPreset p WHERE p.slug = :slug")
  String findNameBySlug(@Param("slug") String slug);

  /**
   * Scalar-only projection (no entity, no lazy {@code removeKeywords} collection)
   * so it's safe to call off the request thread - e.g. from the async generation
   * pipeline, where there's no Hibernate session left open (no open-session-in-view)
   * to back a {@code @Cacheable} Redis write of the full entity.
   */
  @Query("SELECT p.premium FROM DesignPreset p WHERE p.slug = :slug")
  Boolean findPremiumBySlug(@Param("slug") String slug);

  /** Scalar-only projection - see {@link #findPremiumBySlug}. */
  @Query("SELECT DISTINCT p.categoryGroup FROM DesignPreset p "
      + "WHERE p.style = :style AND p.active = true AND p.categoryGroup IS NOT NULL")
  List<String> findDistinctCategoryGroupsByStyle(@Param("style") String style);

  List<DesignPreset> findByCategoryGroupAndActiveTrue(String categoryGroup);

  @Query("SELECT DISTINCT p.categoryGroup FROM DesignPreset p WHERE p.active = true AND p.categoryGroup IS NOT NULL ORDER BY p.categoryGroup")
  List<String> findDistinctCategoryGroups();

  @Query("SELECT p FROM DesignPreset p WHERE p.active = true AND p.categoryGroup = :categoryGroup ORDER BY (p.usageCount + p.priority) DESC")
  List<DesignPreset> findByCategoryGroupOrderByUsageDesc(@Param("categoryGroup") String categoryGroup);
}
