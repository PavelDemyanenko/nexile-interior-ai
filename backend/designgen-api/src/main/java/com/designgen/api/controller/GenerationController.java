package com.designgen.api.controller;

import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.api.dto.response.GenerationResponse;
import com.designgen.application.service.GalleryService;
import com.designgen.application.service.PresetService;
import com.designgen.domain.model.DesignGeneration;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/design")
@RequiredArgsConstructor
public class GenerationController {

    private final GalleryService galleryService;
    private final PresetService presetService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/history")
    public ResponseEntity<Page<GenerationResponse>> getHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String style,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom) {
        String userId = currentUserProvider.getCurrentUserId();
        Pageable pageable = PageRequest.of(page, size);
        Page<DesignGeneration> generations = galleryService.getUserGalleryFiltered(userId, style, dateFrom, pageable);
        return ResponseEntity.ok(generations.map(this::toResponseWithPresetName));
    }

    @GetMapping("/generation/{generationId}")
    public ResponseEntity<GenerationResponse> getGeneration(@PathVariable String generationId) {
        DesignGeneration gen = galleryService.getGeneration(generationId);
        return ResponseEntity.ok(toResponseWithPresetName(gen));
    }

    // The AI's own free-text style/roomType fields are inconsistent/generic ("Универсальный",
    // "Индустриальный (мягкий лофт)") - the curated preset display name (e.g. "Софт Лофт") is
    // what the user actually picked and is what home/gallery cards should show instead. Same
    // pattern as DesignController's single-task response.
    private GenerationResponse toResponseWithPresetName(DesignGeneration gen) {
        GenerationResponse response = GenerationResponse.from(gen);
        if (response != null) {
            presetService.getPresetName(response.getPresetSlug()).ifPresent(response::setPresetName);
        }
        return response;
    }

    @DeleteMapping("/generation/{generationId}")
    public ResponseEntity<Void> deleteGeneration(@PathVariable String generationId) {
        String userId = currentUserProvider.getCurrentUserId();
        galleryService.deleteGeneration(generationId, userId);
        return ResponseEntity.noContent().build();
    }
}
