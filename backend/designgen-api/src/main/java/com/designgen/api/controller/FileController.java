package com.designgen.api.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.HandlerMapping;

import com.designgen.infrastructure.storage.StorageService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
public class FileController {

    private final StorageService storageService;

    @GetMapping("/**")
    public ResponseEntity<byte[]> downloadFile(HttpServletRequest request) {
        String fullPath = (String) request.getAttribute(HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE);
        String prefix = "/api/v1/files/";
        String path = fullPath.substring(fullPath.indexOf(prefix) + prefix.length());

        log.debug("File download request: path={}", path);
        try {
            byte[] content = storageService.download(path);
            String contentType = guessContentType(path);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(content);
        } catch (Exception e) {
            log.warn("File not found: path={}, error={}", path, e.getMessage());
            return ResponseEntity.notFound().build();
        }
    }

    private String guessContentType(String path) {
        if (path.endsWith(".png")) return MediaType.IMAGE_PNG_VALUE;
        if (path.endsWith(".jpg") || path.endsWith(".jpeg")) return MediaType.IMAGE_JPEG_VALUE;
        if (path.endsWith(".gif")) return MediaType.IMAGE_GIF_VALUE;
        if (path.endsWith(".webp")) return "image/webp";
        if (path.endsWith(".pdf")) return MediaType.APPLICATION_PDF_VALUE;
        return MediaType.APPLICATION_OCTET_STREAM_VALUE;
    }
}
