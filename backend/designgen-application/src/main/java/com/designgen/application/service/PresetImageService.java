package com.designgen.application.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.designgen.infrastructure.storage.StorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Uploads admin-supplied preset hero/gallery images into this app's own S3 storage. Unlike
 * {@link ProductImageService}, the source here is already-in-memory multipart bytes (an admin
 * uploading local files), not an external URL to fetch - so this service never downloads
 * anything, it just derives deterministic keys and writes through {@link StorageService}.
 *
 * <p>Keys: {@code presets/{slug}/hero.{ext}} for the single hero image, and
 * {@code presets/{slug}/gallery-1.{ext}}, {@code gallery-2.{ext}}, ... for the gallery, in the
 * order the caller supplied them - mirroring the bare-key convention already used for
 * {@code products/{productId}.{ext}}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PresetImageService {

    private static final String KEY_PREFIX = "presets/";

    private final StorageService storageService;
    private final PresetService presetService;

    /**
     * @param hero    optional new hero image; when absent/empty, {@code imageUrl} is left as is.
     * @param gallery optional new gallery images, in display order; when absent/empty, the
     *                existing {@code galleryImages} is left as is. When present, it fully
     *                replaces the existing list, deleting any now-orphaned trailing S3 keys so a
     *                shrinking gallery between runs doesn't leave stale objects behind.
     * @return the updated preset's image fields, or empty if no preset has this slug.
     */
    public Optional<PresetImageUploadResult> uploadImages(
            String slug, MultipartFile hero, List<MultipartFile> gallery) {
        return presetService.updateBySlug(slug, existing -> {
            if (hero != null && !hero.isEmpty()) {
                String key = KEY_PREFIX + slug + "/hero" + extensionOf(hero);
                upload(key, hero);
                existing.setImageUrl(key);
            }
            if (gallery != null && !gallery.isEmpty()) {
                List<String> oldGallery = existing.getGalleryImages();
                List<String> newGallery = new ArrayList<>();
                for (MultipartFile file : gallery) {
                    if (file == null || file.isEmpty()) {
                        continue;
                    }
                    String key = KEY_PREFIX + slug + "/gallery-" + (newGallery.size() + 1) + extensionOf(file);
                    upload(key, file);
                    newGallery.add(key);
                }
                existing.setGalleryImages(newGallery);
                for (int i = newGallery.size(); i < oldGallery.size(); i++) {
                    storageService.delete(oldGallery.get(i));
                }
            }
        }).map(saved -> new PresetImageUploadResult(saved.getSlug(), saved.getImageUrl(), saved.getGalleryImages()));
    }

    private void upload(String key, MultipartFile file) {
        try {
            storageService.upload(key, file.getBytes(), contentTypeOf(file));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read uploaded file for key " + key, e);
        }
    }

    private static String extensionOf(MultipartFile file) {
        String filename = file.getOriginalFilename();
        if (filename != null) {
            int lastDot = filename.lastIndexOf('.');
            if (lastDot >= 0) {
                String ext = filename.substring(lastDot).toLowerCase();
                if (isRecognizedExtension(ext)) {
                    return ext;
                }
            }
        }
        return extensionFromContentType(file.getContentType());
    }

    private static boolean isRecognizedExtension(String ext) {
        return ext.equals(".jpg") || ext.equals(".jpeg") || ext.equals(".png")
                || ext.equals(".webp") || ext.equals(".gif");
    }

    private static String extensionFromContentType(String contentType) {
        if (contentType == null) {
            return ".jpg";
        }
        return switch (contentType) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            default -> ".jpg";
        };
    }

    private static String contentTypeOf(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType != null && contentType.startsWith("image/")) {
            return contentType;
        }
        return switch (extensionOf(file)) {
            case ".png" -> "image/png";
            case ".webp" -> "image/webp";
            case ".gif" -> "image/gif";
            default -> "image/jpeg";
        };
    }
}
