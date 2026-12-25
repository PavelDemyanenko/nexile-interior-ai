package com.designgen.application.service;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.DesignPreset;
import com.designgen.domain.repository.PresetRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class PresetService {

    private final PresetRepository presetRepository;

    @Cacheable(value = "presets", key = "#slug")
    public Optional<DesignPreset> getBySlug(String slug) {
        log.info("Loading preset from database: {}", slug);
        return presetRepository.findBySlug(slug);
    }

    @Cacheable(value = "presets", key = "'all_active'")
    public List<DesignPreset> getAllActive() {
        log.info("Loading all active presets from database");
        return presetRepository.findAllByActiveTrue();
    }

    // Deliberately NOT @Cacheable: the Redis cache stores values as JSON and a PageImpl cannot be
    // deserialized back (no creator), so the first request filled the cache and every later
    // GET /api/v1/presets answered 500 until the entry expired. A paged query over ~130 rows is cheap.
    public Page<DesignPreset> getAllActivePaged(Pageable pageable) {
        log.info("Loading active presets paged: page={}, size={}", pageable.getPageNumber(), pageable.getPageSize());
        return presetRepository.findAllByActiveTrue(pageable);
    }

    @Cacheable(value = "presets", key = "'style_' + #style")
    public List<DesignPreset> getByStyle(String style) {
        log.info("Loading presets by style: {}", style);
        return presetRepository.findByStyleAndActiveTrue(style);
    }

    @Cacheable(value = "presets", key = "'room_' + #roomType")
    public List<DesignPreset> getByRoomType(String roomType) {
        log.info("Loading presets by room type: {}", roomType);
        return presetRepository.findByRoomTypeAndActiveTrue(roomType);
    }

    @Cacheable(value = "presets", key = "'mood_' + #mood")
    public List<DesignPreset> getByMood(String mood) {
        log.info("Loading presets by mood: {}", mood);
        return presetRepository.findByMoodAndActiveTrue(mood);
    }

    @Cacheable(value = "presets", key = "'popular_' + #pageable.pageNumber + '_' + #pageable.pageSize")
    public List<DesignPreset> getPopular(Pageable pageable) {
        log.info("Loading popular presets");
        return presetRepository.findMostPopular(pageable);
    }

    @Cacheable(value = "presets", key = "'search_' + #keyword")
    public List<DesignPreset> searchByKeyword(String keyword) {
        log.info("Searching presets by keyword: {}", keyword);
        return presetRepository.searchByKeyword(keyword);
    }

    @Cacheable(value = "presets", key = "'categories'")
    public List<String> getCategories() {
        log.info("Loading distinct category groups");
        return presetRepository.findDistinctCategoryGroups();
    }

    /**
     * Best-effort categoryGroup lookup by the free-text {@code style} label, for
     * generations recorded before {@code presetSlug} was captured (or made without
     * a preset at all). {@code style} can be shared across presets in different
     * groups (e.g. "Арт-деко"), so this only returns a value when every active
     * preset with that style agrees on one group — otherwise it's genuinely
     * ambiguous and returning a guess would just reintroduce the old bug.
     *
     * <p>Uses a scalar-only projection rather than {@link #getByStyle} - see
     * {@link #getCategoryGroupBySlug} for why returning full entities here would
     * be unsafe off the request thread.
     */
    @Cacheable(value = "presets", key = "'category_by_style_' + #style", unless = "#result == null")
    public Optional<String> resolveCategoryGroupByStyle(String style) {
        List<String> groups = presetRepository.findDistinctCategoryGroupsByStyle(style);
        return groups.size() == 1 ? Optional.of(groups.get(0)) : Optional.empty();
    }

    /**
     * CategoryGroup for a single preset slug. Uses a scalar-only native query
     * (not {@link #getBySlug}) because this is called from the async generation
     * pipeline, off the request thread - with no open-session-in-view there, a
     * {@code @Cacheable} Redis write of the full entity would try to serialize
     * the lazy {@code removeKeywords} collection and blow up with a
     * {@code LazyInitializationException}.
     */
    @Cacheable(value = "presets", key = "'category_group_of_' + #slug", unless = "#result == null")
    public Optional<String> getCategoryGroupBySlug(String slug) {
        return Optional.ofNullable(presetRepository.findCategoryGroupBySlug(slug));
    }

    /** Scalar-only projection - see {@link #getCategoryGroupBySlug}. */
    @Cacheable(value = "presets", key = "'premium_' + #slug")
    public boolean isPremium(String slug) {
        return Boolean.TRUE.equals(presetRepository.findPremiumBySlug(slug));
    }

    /**
     * Display name for a preset slug (e.g. "Французский Шик") - distinct from
     * {@code style}, which is the broader style-family taxonomy value and can be
     * shared across presets with very different names. Scalar-only projection -
     * see {@link #getCategoryGroupBySlug}.
     */
    @Cacheable(value = "presets", key = "'name_of_' + #slug", unless = "#result == null")
    public Optional<String> getPresetName(String slug) {
        return Optional.ofNullable(presetRepository.findNameBySlug(slug));
    }

    @Cacheable(value = "presets", key = "'category_' + #categoryGroup")
    public List<DesignPreset> getByCategoryGroup(String categoryGroup) {
        log.info("Loading presets by category group: {}", categoryGroup);
        return presetRepository.findByCategoryGroupOrderByUsageDesc(categoryGroup);
    }

    public boolean existsBySlug(String slug) {
        return presetRepository.existsBySlug(slug);
    }

    @Transactional
    @CacheEvict(value = "presets", allEntries = true)
    public void incrementUsage(String slug) {
        log.info("Incrementing usage count for preset: {}", slug);
        presetRepository.incrementUsage(slug);
    }

    @Transactional
    @CacheEvict(value = "presets", allEntries = true)
    public DesignPreset save(DesignPreset preset) {
        log.info("Saving preset: {}", preset.getSlug());
        return presetRepository.save(preset);
    }

    @Transactional
    @CacheEvict(value = "presets", allEntries = true)
    public Optional<DesignPreset> updateBySlug(String slug, Consumer<DesignPreset> updater) {
        log.info("Updating preset: {}", slug);
        return presetRepository.findBySlug(slug).map(existing -> {
            updater.accept(existing);
            return presetRepository.save(existing);
        });
    }

    @Transactional
    @CacheEvict(value = "presets", allEntries = true)
    public void delete(String slug) {
        log.info("Deleting preset: {}", slug);
        presetRepository.findBySlug(slug).ifPresent(preset -> {
            preset.deactivate();
            presetRepository.save(preset);
        });
    }

    @CacheEvict(value = "presets", allEntries = true)
    public void clearCache() {
        log.info("Clearing presets cache");
    }
}
