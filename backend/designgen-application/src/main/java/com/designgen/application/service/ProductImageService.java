package com.designgen.application.service;

import org.springframework.stereotype.Service;

import com.designgen.infrastructure.storage.DownloadedImage;
import com.designgen.infrastructure.storage.ImageDownloader;
import com.designgen.infrastructure.storage.StorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Mirrors a product's external image (CDN link from CSV import) into this app's own S3 storage,
 * exactly like {@link DesignPdfService#ensurePdf} caches a rendered PDF: check for an existing
 * copy first, download+upload only if missing, and never lose the image outright on failure.
 *
 * <p>This isn't just a display concern - {@code GoogleGenAiGateway} downloads a product's
 * {@code imageUrl} on every generation request that uses it as an AI vision anchor, with no
 * caching of its own, so an external CDN outage or hotlink block degrades AI output quality
 * silently. Mirroring at import time removes that live dependency entirely.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductImageService {

    private static final String KEY_PREFIX = "products/";
    private static final String DEFAULT_EXTENSION = ".jpg";

    private final StorageService storageService;
    private final ImageDownloader imageDownloader;

    /**
     * @param productId  the product's stable business key, used as the deterministic storage key
     *                   so repeated imports don't re-download an already-mirrored image.
     * @param sourceUrl  the raw value from the CSV row - may be {@code null}/blank, already an
     *                   internal key from a prior import, or an external {@code http(s)} URL.
     * @return the internal storage key on success; the original {@code sourceUrl} unchanged if
     *         it's blank, already internal, or mirroring failed (logged, never thrown) - a
     *         working external link beats losing the image entirely.
     */
    public String mirrorImage(String productId, String sourceUrl) {
        if (sourceUrl == null || sourceUrl.isBlank() || !isExternalUrl(sourceUrl)) {
            return sourceUrl;
        }

        String key = KEY_PREFIX + productId + extensionFromUrl(sourceUrl);
        try {
            if (!storageService.exists(key)) {
                DownloadedImage image = imageDownloader.download(sourceUrl);
                String contentType = image.contentType() != null ? image.contentType() : guessContentType(key);
                storageService.upload(key, image.bytes(), contentType);
            }
            return key;
        } catch (Exception e) {
            log.warn("Failed to mirror product image for {} from {}: {}", productId, sourceUrl, e.getMessage());
            return sourceUrl;
        }
    }

    private static boolean isExternalUrl(String url) {
        return url.startsWith("http://") || url.startsWith("https://");
    }

    private static String extensionFromUrl(String url) {
        String path = url;
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        int lastDot = path.lastIndexOf('.');
        int lastSlash = path.lastIndexOf('/');
        if (lastDot > lastSlash) {
            String ext = path.substring(lastDot).toLowerCase();
            if (ext.equals(".jpg") || ext.equals(".jpeg") || ext.equals(".png") || ext.equals(".webp") || ext.equals(".gif")) {
                return ext;
            }
        }
        return DEFAULT_EXTENSION;
    }

    private static String guessContentType(String key) {
        if (key.endsWith(".png")) {
            return "image/png";
        }
        if (key.endsWith(".webp")) {
            return "image/webp";
        }
        if (key.endsWith(".gif")) {
            return "image/gif";
        }
        return "image/jpeg";
    }
}
