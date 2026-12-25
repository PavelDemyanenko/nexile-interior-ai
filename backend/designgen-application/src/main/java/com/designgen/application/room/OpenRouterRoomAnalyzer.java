package com.designgen.application.room;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.designgen.application.ai.OpenRouterChatClient;
import com.designgen.infrastructure.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * {@link RoomAnalyzer} on a cheap OpenRouter vision model (default {@code google/gemini-2.5-flash-lite},
 * ~$0.0003 per call). One analysis is unreliable, so every photo is analysed three times at different sizes
 * (1280/960/640 px, in parallel) and the answers are merged by {@link RoomAnalysisConsensus}. An answer that is not
 * valid JSON (the model sometimes loops until {@code max_tokens}) counts as a missing vote. Results for uploaded
 * photos are cached in Redis as a JSON string (Spring's Jackson cache cannot round-trip records).
 */
@Slf4j
@Component
@ConditionalOnExpression("'${llm.provider:}' == 'openrouter' and ${room-analysis.enabled:true}")
public class OpenRouterRoomAnalyzer implements RoomAnalyzer {

    static final int[] SIZES = {1280, 960, 640};
    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(45);
    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final String CACHE_PREFIX = "room-analysis:v1:";

    private static final String PROMPT =
            "Проанализируй фотографию комнаты для подбора мебели. Стены указывай относительно камеры "
                    + "(back — стена напротив камеры). existing — крупные и средние предметы, которые уже стоят в комнате. "
                    + "freeFloor — зоны свободного пола, где реально можно поставить ещё предмет мебели, не загородив проход "
                    + "и не сдвигая имеющуюся мебель; если сомневаешься — не указывай зону. freeWall — свободные участки "
                    + "стен для полок и картин. note — до 15 слов.";

    private static final List<String> WALLS = List.of("left", "right", "back", "front");
    private static final List<String> SIZE_ENUM = RoomAnalysis.SIZES;

    static final Map<String, Object> RESPONSE_FORMAT = Map.of(
            "type", "json_schema",
            "json_schema", Map.of("name", "room", "strict", true, "schema", schema()));

    private final StorageService storageService;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<StringRedisTemplate> redis;
    private final ExecutorService executor = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "room-analysis");
        t.setDaemon(true);
        return t;
    });

    @Value("${openrouter.api-key:}")
    private String apiKey;

    @Value("${room-analysis.model:${openrouter.vision-model:google/gemini-2.5-flash-lite}}")
    private String model;

    @Value("${openrouter.base-url:https://openrouter.ai/api/v1/chat/completions}")
    private String chatCompletionsUrl;

    public OpenRouterRoomAnalyzer(StorageService storageService, ObjectMapper objectMapper,
                                  ObjectProvider<StringRedisTemplate> redis) {
        this.storageService = storageService;
        this.objectMapper = objectMapper;
        this.redis = redis;
    }

    @Override
    public Optional<RoomAnalysis> analyzeStored(String storagePath) {
        if (storagePath == null || storagePath.isBlank() || apiKey == null || apiKey.isBlank()) {
            return Optional.empty();
        }
        Optional<RoomAnalysis> cached = readCache(storagePath);
        if (cached.isPresent()) {
            return cached;
        }
        try {
            byte[] bytes = storageService.download(storagePath);
            Optional<RoomAnalysis> result = analyze(bytes);
            result.ifPresent(r -> writeCache(storagePath, r));
            return result;
        } catch (Exception e) {
            log.warn("Room analysis of {} skipped: {}", storagePath, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public Optional<RoomAnalysis> analyze(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0 || apiKey == null || apiKey.isBlank()) {
            return Optional.empty();
        }
        try {
            List<CompletableFuture<RoomAnalysis>> futures = new ArrayList<>();
            for (int size : SIZES) {
                byte[] scaled = scaleToJpeg(imageBytes, size);
                futures.add(CompletableFuture.supplyAsync(() -> singleAnalysis(scaled), executor));
            }
            List<RoomAnalysis> votes = futures.stream().map(CompletableFuture::join).toList();
            long valid = votes.stream().filter(v -> v != null).count();
            Optional<RoomAnalysis> merged = RoomAnalysisConsensus.merge(votes);
            log.info("Room analysis: {} of {} votes valid, consensus {}", valid, votes.size(),
                    merged.isPresent() ? "reached" : "not reached");
            return merged;
        } catch (Exception e) {
            log.warn("Room analysis failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /** One vision call with a single retry; a broken/truncated answer is {@code null} (a missing vote). */
    RoomAnalysis singleAnalysis(byte[] jpeg) {
        OpenRouterChatClient client = new OpenRouterChatClient(objectMapper, chatCompletionsUrl, apiKey, CALL_TIMEOUT);
        Exception last = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                Map<String, Object> body = Map.of(
                        "model", model,
                        "temperature", 0,
                        "max_tokens", 1500,
                        "messages", List.of(Map.of("role", "user", "content", List.of(
                                Map.of("type", "text", "text", PROMPT),
                                OpenRouterChatClient.imagePart(jpeg)))),
                        "response_format", RESPONSE_FORMAT,
                        "provider", Map.of("require_parameters", true));
                JsonNode root = client.call(body);
                JsonNode usage = root.path("usage");
                log.debug("Room analysis call: model={}, usage={}", root.path("model").asText(null), usage);
                String content = root.path("choices").path(0).path("message").path("content").asText("");
                return objectMapper.readValue(content, RoomAnalysis.class);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            } catch (Exception e) {
                last = e;
            }
        }
        log.warn("Room analysis call gave no usable answer: {}", last == null ? "?" : last.getMessage());
        return null;
    }

    static byte[] scaleToJpeg(byte[] bytes, int maxSide) throws java.io.IOException {
        BufferedImage src = ImageIO.read(new ByteArrayInputStream(bytes));
        if (src == null) {
            throw new java.io.IOException("not a decodable image");
        }
        int w = src.getWidth();
        int h = src.getHeight();
        double scale = Math.min(1.0, (double) maxSide / Math.max(w, h));
        int nw = Math.max(1, (int) Math.round(w * scale));
        int nh = Math.max(1, (int) Math.round(h * scale));
        BufferedImage rgb = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = rgb.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(rgb, "jpg", out);
        return out.toByteArray();
    }

    private Optional<RoomAnalysis> readCache(String path) {
        try {
            StringRedisTemplate template = redis.getIfAvailable();
            if (template == null) {
                return Optional.empty();
            }
            String json = template.opsForValue().get(CACHE_PREFIX + path);
            return json == null ? Optional.empty() : Optional.of(objectMapper.readValue(json, RoomAnalysis.class));
        } catch (Exception e) {
            log.debug("Room analysis cache read failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private void writeCache(String path, RoomAnalysis analysis) {
        try {
            StringRedisTemplate template = redis.getIfAvailable();
            if (template != null) {
                template.opsForValue().set(CACHE_PREFIX + path, objectMapper.writeValueAsString(analysis), CACHE_TTL);
            }
        } catch (Exception e) {
            log.debug("Room analysis cache write failed: {}", e.getMessage());
        }
    }

    private static Map<String, Object> obj(Map<String, Object> props, String... required) {
        return Map.of("type", "object", "properties", props, "required", List.of(required),
                "additionalProperties", false);
    }

    private static Map<String, Object> enumOf(List<String> values) {
        return Map.of("type", "string", "enum", values);
    }

    private static Map<String, Object> array(Map<String, Object> item) {
        return Map.of("type", "array", "items", item);
    }

    private static Map<String, Object> schema() {
        List<String> wallsAndCenter = new ArrayList<>(WALLS);
        wallsAndCenter.add("center");
        Map<String, Object> wallSize = obj(Map.of("wall", enumOf(WALLS), "size", enumOf(SIZE_ENUM)), "wall", "size");
        Map<String, Object> item = obj(Map.of(
                "category", enumOf(List.of("sofa", "armchair", "chair", "table", "bed", "wardrobe", "cabinet", "shelf",
                        "tv_unit", "desk", "lighting", "rug", "curtain", "art", "plant", "decor", "other")),
                "wall", enumOf(wallsAndCenter),
                "frameShare", enumOf(SIZE_ENUM)), "category", "wall", "frameShare");
        Map<String, Object> zone = obj(Map.of(
                "zone", enumOf(List.of("left", "right", "center", "front-left", "front-right", "front-center",
                        "back-left", "back-right")),
                "size", enumOf(SIZE_ENUM)), "zone", "size");
        return obj(Map.of(
                "roomType", enumOf(List.of("living_room", "bedroom", "kitchen", "dining_room", "hallway", "kids_room",
                        "office", "bathroom", "other")),
                "windows", array(wallSize),
                "doors", array(obj(Map.of("wall", enumOf(WALLS)), "wall")),
                "existing", array(item),
                "freeFloor", array(zone),
                "freeWall", array(wallSize),
                "note", Map.of("type", "string")),
                "roomType", "windows", "doors", "existing", "freeFloor", "freeWall", "note");
    }
}
