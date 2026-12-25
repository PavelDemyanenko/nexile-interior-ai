package com.designgen.api.controller;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.designgen.api.dto.request.PresetRequest;
import com.designgen.api.dto.response.PresetImageUploadResponse;
import com.designgen.api.dto.response.PresetResponse;
import com.designgen.api.mapper.PresetMapper;
import com.designgen.application.service.PresetImageService;
import com.designgen.application.service.PresetService;
import com.designgen.domain.model.DesignPreset;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/presets")
@RequiredArgsConstructor
public class PresetController {

    private final PresetService presetService;
    private final PresetMapper presetMapper;
    private final PresetImageService presetImageService;

    @GetMapping
    public ResponseEntity<Page<PresetResponse>> getAllPresets(
            @PageableDefault(size = 20) Pageable pageable) {
        log.info("Getting all presets");
        Page<PresetResponse> presets = presetService.getAllActivePaged(pageable).map(presetMapper::toResponse);
        return ResponseEntity.ok(presets);
    }

    @GetMapping("/all")
    public ResponseEntity<List<PresetResponse>> getAllPresetsList() {
        log.info("Getting all presets as list");
        List<PresetResponse> presets = presetService.getAllActive().stream()
                .map(presetMapper::toResponse).toList();
        return ResponseEntity.ok(presets);
    }

    @GetMapping("/{slug}")
    public ResponseEntity<PresetResponse> getPresetBySlug(@PathVariable String slug) {
        log.info("Getting preset by slug: {}", slug);
        return presetService.getBySlug(slug)
                .map(presetMapper::toResponse)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/search")
    public ResponseEntity<List<PresetResponse>> searchPresets(@RequestParam String keyword) {
        log.info("Searching presets by keyword: {}", keyword);
        List<PresetResponse> presets = presetService.searchByKeyword(keyword).stream()
                .map(presetMapper::toResponse).toList();
        return ResponseEntity.ok(presets);
    }

    @GetMapping("/style/{style}")
    public ResponseEntity<List<PresetResponse>> getPresetsByStyle(@PathVariable String style) {
        log.info("Getting presets by style: {}", style);
        List<PresetResponse> presets = presetService.getByStyle(style).stream()
                .map(presetMapper::toResponse).toList();
        return ResponseEntity.ok(presets);
    }

    @GetMapping("/popular")
    public ResponseEntity<List<PresetResponse>> getPopularPresets(
            @PageableDefault(size = 10) Pageable pageable) {
        log.info("Getting popular presets");
        List<PresetResponse> presets = presetService.getPopular(pageable).stream()
                .map(presetMapper::toResponse).toList();
        return ResponseEntity.ok(presets);
    }

    @GetMapping("/room/{roomType}")
    public ResponseEntity<List<PresetResponse>> getPresetsByRoomType(@PathVariable String roomType) {
        log.info("Getting presets by room type: {}", roomType);
        List<PresetResponse> presets = presetService.getByRoomType(roomType).stream()
                .map(presetMapper::toResponse).toList();
        return ResponseEntity.ok(presets);
    }

    @GetMapping("/mood/{mood}")
    public ResponseEntity<List<PresetResponse>> getPresetsByMood(@PathVariable String mood) {
        log.info("Getting presets by mood: {}", mood);
        List<PresetResponse> presets = presetService.getByMood(mood).stream()
                .map(presetMapper::toResponse).toList();
        return ResponseEntity.ok(presets);
    }

    @GetMapping("/categories")
    public ResponseEntity<List<String>> getCategories() {
        log.info("Getting all preset categories");
        return ResponseEntity.ok(presetService.getCategories());
    }

    @GetMapping("/category/{categoryGroup}")
    public ResponseEntity<List<PresetResponse>> getPresetsByCategoryGroup(@PathVariable String categoryGroup) {
        log.info("Getting presets by category group: {}", categoryGroup);
        List<PresetResponse> presets = presetService.getByCategoryGroup(categoryGroup).stream()
                .map(presetMapper::toResponse).toList();
        return ResponseEntity.ok(presets);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PresetResponse> createPreset(@Valid @RequestBody PresetRequest request) {
        log.info("Creating preset: {}", request.getName());
        if (presetService.existsBySlug(request.getSlug())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        DesignPreset preset = presetMapper.toEntity(request);
        DesignPreset saved = presetService.save(preset);
        return ResponseEntity.status(HttpStatus.CREATED).body(presetMapper.toResponse(saved));
    }

    @PutMapping("/{slug}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PresetResponse> updatePreset(
            @PathVariable String slug, @Valid @RequestBody PresetRequest request) {
        log.info("Updating preset: {}", slug);
        return presetService.updateBySlug(slug, existing -> {
                    existing.setName(request.getName());
                    existing.setDescription(request.getDescription());
                    existing.setPrompt(request.getPrompt());
                    existing.setNegativePrompt(request.getNegativePrompt());
                    existing.setRemoveKeywords(request.getRemoveKeywords());
                    existing.setStyle(request.getStyle());
                    existing.setColorPalette(request.getColorPalette());
                    existing.setMood(request.getMood());
                    existing.setRoomType(request.getRoomType());
                    if (request.getPremium() != null) {
                        existing.setPremium(request.getPremium());
                    }
                })
                .map(presetMapper::toResponse)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping(value = "/{slug}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PresetImageUploadResponse> uploadPresetImages(
            @PathVariable String slug,
            @RequestParam(value = "hero", required = false) MultipartFile hero,
            @RequestParam(value = "gallery", required = false) List<MultipartFile> gallery) {
        log.info("Uploading preset images: {}", slug);
        return presetImageService.uploadImages(slug, hero, gallery)
                .map(PresetImageUploadResponse::from)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{slug}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deletePreset(@PathVariable String slug) {
        log.info("Deleting preset: {}", slug);
        if (presetService.getBySlug(slug).isPresent()) {
            presetService.delete(slug);
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }
}
