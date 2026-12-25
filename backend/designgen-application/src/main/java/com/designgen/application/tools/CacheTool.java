package com.designgen.application.tools;

import java.util.List;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

import com.designgen.infrastructure.storage.StorageService;
import com.designgen.infrastructure.vector.EmbeddingService;
import com.designgen.infrastructure.vector.VectorDatabase;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBean(VectorDatabase.class)
public class CacheTool {

    private final VectorDatabase vectorDB;
    private final EmbeddingService embeddingService;
    private final StorageService storageService;

    @Tool(description = """
            Проверяет, есть ли в кеше изображение для семантически похожего запроса.
            Возвращает URL изображения, если найдено, иначе null.
            """)
    public String findCachedImage(String prompt) {
        log.info("Tool: findCachedImage prompt length={}", prompt.length());
        try {
            float[] embedding = embeddingService.encode(prompt);
            List<VectorDatabase.SearchResult> results = vectorDB.search(embedding, 1);
            if (!results.isEmpty() && results.get(0).similarity() > 0.9) {
                String imagePath = results.get(0).metadata();
                String url = storageService.getUrl(imagePath);
                log.info("Cache hit: {} (similarity={})", url, results.get(0).similarity());
                return url;
            }
            log.info("Cache miss for prompt");
            return null;
        } catch (Exception e) {
            log.error("findCachedImage failed", e);
            return "Error searching cache: " + e.getMessage();
        }
    }

    @Tool(description = "Сохраняет изображение в кеш для будущих семантических поисков")
    public String cacheImage(String prompt, String imagePath) {
        log.info("Tool: cacheImage prompt length={}, path={}", prompt.length(), imagePath);
        try {
            float[] embedding = embeddingService.encode(prompt);
            vectorDB.insert(embedding, imagePath, prompt);
            log.info("Image cached: {}", imagePath);
            return "Cached successfully: " + imagePath;
        } catch (Exception e) {
            log.error("cacheImage failed", e);
            return "Error caching image: " + e.getMessage();
        }
    }
}
