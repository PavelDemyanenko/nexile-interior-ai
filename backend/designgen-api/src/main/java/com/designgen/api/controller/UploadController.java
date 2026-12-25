package com.designgen.api.controller;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.designgen.api.dto.response.UploadResponse;
import com.designgen.infrastructure.storage.StorageService;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/uploads")
@RequiredArgsConstructor
public class UploadController {

    private final StorageService storageService;
    private final CurrentUserProvider currentUserProvider;

    private static final long MAX_FILE_SIZE = 20 * 1024 * 1024; // 20 MB

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "contentType", required = false) String contentType) {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("File size exceeds 20 MB limit");
        }
        String userId = currentUserProvider.getCurrentUserId();
        String ct = contentType != null ? contentType : file.getContentType() != null
                ? file.getContentType() : MediaType.IMAGE_JPEG_VALUE;
        String extension = guessExtension(ct);
        String imagePath = String.format("uploads/%s/%s/%s%s",
                userId, LocalDate.now(), UUID.randomUUID(), extension);
        try {
            storageService.upload(imagePath, file.getBytes(), ct);
        } catch (Exception e) {
            log.error("Upload failed for user {}: {}", userId, e.getMessage(), e);
            throw new IllegalStateException("Failed to upload file", e);
        }
        String url = storageService.getUrl(imagePath, 3600);
        log.info("File uploaded: userId={}, path={}, size={}", userId, imagePath, file.getSize());
        return ResponseEntity.ok(UploadResponse.builder().imagePath(imagePath).url(url).build());
    }

    private String guessExtension(String contentType) {
        return switch (contentType) {
            case MediaType.IMAGE_JPEG_VALUE, "image/jpg" -> ".jpg";
            case MediaType.IMAGE_PNG_VALUE -> ".png";
            case MediaType.IMAGE_GIF_VALUE -> ".gif";
            case "image/webp" -> ".webp";
            default -> "";
        };
    }
}
