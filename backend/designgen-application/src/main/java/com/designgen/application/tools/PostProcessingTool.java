package com.designgen.application.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

import com.designgen.infrastructure.image.ImageProcessor;
import com.designgen.infrastructure.storage.StorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBean(ImageProcessor.class)
public class PostProcessingTool {

    private final ImageProcessor imageProcessor;
    private final StorageService storageService;

    @Tool(description = "Увеличивает разрешение изображения (upscale) до 2K или 4K. Возвращает путь к обработанному изображению.")
    public String upscale(String imagePath, String targetResolution) {
        log.info("Tool: upscale path={}, target={}", imagePath, targetResolution);
        try {
            byte[] image = storageService.download(imagePath);
            byte[] upscaled = imageProcessor.upscale(image, targetResolution);
            String newPath = "processed/" + java.util.UUID.randomUUID() + ".png";
            storageService.upload(newPath, upscaled, "image/png");
            log.info("Upscaled image saved to: {}", newPath);
            return newPath;
        } catch (Exception e) {
            log.error("upscale failed", e);
            return "Error upscaling image: " + e.getMessage();
        }
    }

    @Tool(description = "Обрезает изображение до указанных размеров. Возвращает путь к обработанному изображению.")
    public String crop(String imagePath, int width, int height) {
        log.info("Tool: crop path={}, {}x{}", imagePath, width, height);
        try {
            byte[] image = storageService.download(imagePath);
            byte[] cropped = imageProcessor.crop(image, width, height);
            String newPath = "processed/" + java.util.UUID.randomUUID() + ".png";
            storageService.upload(newPath, cropped, "image/png");
            log.info("Cropped image saved to: {}", newPath);
            return newPath;
        } catch (Exception e) {
            log.error("crop failed", e);
            return "Error cropping image: " + e.getMessage();
        }
    }

    @Tool(description = "Улучшает качество изображения (denoise, sharpen). Возвращает путь к обработанному изображению.")
    public String enhance(String imagePath) {
        log.info("Tool: enhance path={}", imagePath);
        try {
            byte[] image = storageService.download(imagePath);
            byte[] enhanced = imageProcessor.enhance(image);
            String newPath = "processed/" + java.util.UUID.randomUUID() + ".png";
            storageService.upload(newPath, enhanced, "image/png");
            log.info("Enhanced image saved to: {}", newPath);
            return newPath;
        } catch (Exception e) {
            log.error("enhance failed", e);
            return "Error enhancing image: " + e.getMessage();
        }
    }
}
