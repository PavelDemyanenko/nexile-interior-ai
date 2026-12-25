package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import com.designgen.domain.model.DesignPreset;
import com.designgen.infrastructure.storage.StorageService;

@ExtendWith(MockitoExtension.class)
@DisplayName("PresetImageService unit tests")
class PresetImageServiceTest {

    @Mock
    private StorageService storageService;
    @Mock
    private PresetService presetService;

    @InjectMocks
    private PresetImageService presetImageService;

    private void stubUpdate(DesignPreset preset) {
        when(presetService.updateBySlug(eq(preset.getSlug()), any())).thenAnswer(invocation -> {
            Consumer<DesignPreset> updater = invocation.getArgument(1);
            updater.accept(preset);
            return Optional.of(preset);
        });
    }

    @Test
    @DisplayName("unknown slug returns empty without touching storage")
    void unknownSlugReturnsEmpty() {
        when(presetService.updateBySlug(eq("missing"), any())).thenReturn(Optional.empty());

        Optional<PresetImageUploadResult> result = presetImageService.uploadImages("missing", null, null);

        assertThat(result).isEmpty();
        verify(storageService, never()).upload(anyString(), any(byte[].class), anyString());
    }

    @Test
    @DisplayName("hero-only upload sets imageUrl and leaves galleryImages untouched")
    void heroOnlyUploadSetsImageUrl() {
        DesignPreset preset = DesignPreset.builder().slug("scandi").galleryImages(List.of("presets/scandi/gallery-1.jpg")).build();
        stubUpdate(preset);
        MultipartFile hero = new MockMultipartFile("hero", "preview.jpg", "image/jpeg", new byte[]{1, 2, 3});

        Optional<PresetImageUploadResult> result = presetImageService.uploadImages("scandi", hero, null);

        assertThat(result).isPresent();
        assertThat(result.get().imageUrl()).isEqualTo("presets/scandi/hero.jpg");
        assertThat(result.get().galleryImages()).containsExactly("presets/scandi/gallery-1.jpg");
        verify(storageService).upload(eq("presets/scandi/hero.jpg"), eq(new byte[]{1, 2, 3}), eq("image/jpeg"));
    }

    @Test
    @DisplayName("gallery-only upload replaces the list in request order")
    void galleryOnlyUploadReplacesList() {
        DesignPreset preset = DesignPreset.builder().slug("scandi").imageUrl("presets/scandi/hero.jpg").build();
        stubUpdate(preset);
        List<MultipartFile> gallery = List.of(
                new MockMultipartFile("gallery", "examples.jpg", "image/jpeg", new byte[]{1}),
                new MockMultipartFile("gallery", "inspiration_1.jpg", "image/jpeg", new byte[]{2}));

        Optional<PresetImageUploadResult> result = presetImageService.uploadImages("scandi", null, gallery);

        assertThat(result).isPresent();
        assertThat(result.get().imageUrl()).isEqualTo("presets/scandi/hero.jpg");
        assertThat(result.get().galleryImages()).containsExactly("presets/scandi/gallery-1.jpg", "presets/scandi/gallery-2.jpg");
        verify(storageService).upload(eq("presets/scandi/gallery-1.jpg"), eq(new byte[]{1}), eq("image/jpeg"));
        verify(storageService).upload(eq("presets/scandi/gallery-2.jpg"), eq(new byte[]{2}), eq("image/jpeg"));
    }

    @Test
    @DisplayName("both hero and gallery are updated from a single call")
    void heroAndGalleryBothUpdated() {
        DesignPreset preset = DesignPreset.builder().slug("scandi").build();
        stubUpdate(preset);
        MultipartFile hero = new MockMultipartFile("hero", "preview.jpg", "image/jpeg", new byte[]{1});
        List<MultipartFile> gallery = List.of(new MockMultipartFile("gallery", "examples.jpg", "image/jpeg", new byte[]{2}));

        Optional<PresetImageUploadResult> result = presetImageService.uploadImages("scandi", hero, gallery);

        assertThat(result).isPresent();
        assertThat(result.get().imageUrl()).isEqualTo("presets/scandi/hero.jpg");
        assertThat(result.get().galleryImages()).containsExactly("presets/scandi/gallery-1.jpg");
    }

    @Test
    @DisplayName("a shrinking gallery deletes now-orphaned trailing keys")
    void shrinkingGalleryDeletesOrphanedKeys() {
        DesignPreset preset = DesignPreset.builder().slug("scandi")
                .galleryImages(List.of("presets/scandi/gallery-1.jpg", "presets/scandi/gallery-2.jpg", "presets/scandi/gallery-3.jpg"))
                .build();
        stubUpdate(preset);
        List<MultipartFile> gallery = List.of(new MockMultipartFile("gallery", "examples.jpg", "image/jpeg", new byte[]{1}));

        presetImageService.uploadImages("scandi", null, gallery);

        verify(storageService).delete("presets/scandi/gallery-2.jpg");
        verify(storageService).delete("presets/scandi/gallery-3.jpg");
    }

    @Test
    @DisplayName("empty multipart parts are skipped, not uploaded as empty objects")
    void emptyPartsAreSkipped() {
        DesignPreset preset = DesignPreset.builder().slug("scandi").build();
        stubUpdate(preset);
        MultipartFile emptyHero = new MockMultipartFile("hero", "preview.jpg", "image/jpeg", new byte[0]);
        List<MultipartFile> gallery = List.of(new MockMultipartFile("gallery", "examples.jpg", "image/jpeg", new byte[0]));

        Optional<PresetImageUploadResult> result = presetImageService.uploadImages("scandi", emptyHero, gallery);

        assertThat(result).isPresent();
        assertThat(result.get().imageUrl()).isNull();
        assertThat(result.get().galleryImages()).isEmpty();
        verify(storageService, never()).upload(anyString(), any(byte[].class), anyString());
    }

    @Test
    @DisplayName("no hero and no gallery leaves existing fields untouched")
    void absentPartsLeaveExistingFieldsUntouched() {
        DesignPreset preset = DesignPreset.builder().slug("scandi")
                .imageUrl("presets/scandi/hero.jpg")
                .galleryImages(List.of("presets/scandi/gallery-1.jpg"))
                .build();
        stubUpdate(preset);

        Optional<PresetImageUploadResult> result = presetImageService.uploadImages("scandi", null, null);

        assertThat(result).isPresent();
        assertThat(result.get().imageUrl()).isEqualTo("presets/scandi/hero.jpg");
        assertThat(result.get().galleryImages()).containsExactly("presets/scandi/gallery-1.jpg");
        verify(storageService, never()).upload(anyString(), any(byte[].class), anyString());
        verify(storageService, never()).delete(anyString());
    }
}
