package com.designgen.application.ai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import com.designgen.infrastructure.storage.ImageDownloader;
import com.designgen.infrastructure.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * {@link ProductVisibilityChecker} on a cheap OpenRouter vision model (default {@code google/gemini-2.5-flash-lite},
 * ~$0.0005 per check with 9 images - measured, and better than gemini-3.5-flash-lite on the same cases at a ninth of
 * the price). One request: the generated picture plus every product photo, answered as strict JSON.
 * Active with {@code llm.provider=openrouter}; switch off with {@code product.visibility-check.enabled=false}.
 */
@Slf4j
@Component
@ConditionalOnExpression("'${llm.provider:}' == 'openrouter' and ${product.visibility-check.enabled:true}")
@RequiredArgsConstructor
public class OpenRouterProductVisibilityChecker implements ProductVisibilityChecker {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(45);

    private static final String INSTRUCTION =
            "Ниже: (1) сгенерированное изображение интерьера и (2) фотографии товаров-референсов с их id. "
                    + "Для КАЖДОГО товара определи, виден ли на изображении интерьера именно этот предмет "
                    + "(тот же тип и близкий вид: форма, цвет, материал; точное совпадение модели не требуется). "
                    + "Похожий предмет другого типа не считается. "
                    + "Верни запись для каждого id. В evidence кратко (до 12 слов) укажи, где предмет виден, "
                    + "или что его нет.";

    private static final Map<String, Object> RESPONSE_FORMAT = Map.of(
            "type", "json_schema",
            "json_schema", Map.of(
                    "name", "product_visibility",
                    "strict", true,
                    "schema", Map.of(
                            "type", "object",
                            "properties", Map.of("products", Map.of(
                                    "type", "array",
                                    "items", Map.of(
                                            "type", "object",
                                            "properties", Map.of(
                                                    "id", Map.of("type", "string"),
                                                    "visible", Map.of("type", "boolean"),
                                                    "evidence", Map.of("type", "string")),
                                            "required", List.of("id", "visible", "evidence"),
                                            "additionalProperties", false))),
                            "required", List.of("products"),
                            "additionalProperties", false)));

    private final StorageService storageService;
    private final ImageDownloader imageDownloader;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Value("${openrouter.api-key:}")
    private String apiKey;

    @Value("${openrouter.vision-model:google/gemini-2.5-flash-lite}")
    private String model;

    /** Same endpoint property as {@link OpenRouterAiGateway}; overridable for tests. */
    @Value("${openrouter.base-url:https://openrouter.ai/api/v1/chat/completions}")
    private String chatCompletionsUrl;

    @Override
    public List<Map<String, Object>> annotate(String generatedImagePath, List<Map<String, Object>> products) {
        if (products == null || products.isEmpty() || generatedImagePath == null || generatedImagePath.isBlank()
                || apiKey == null || apiKey.isBlank()) {
            return products;
        }
        try {
            byte[] generated = download(generatedImagePath);
            if (generated == null || generated.length == 0) {
                log.warn("Product visibility check skipped: generated image {} not readable", generatedImagePath);
                return products;
            }

            List<Map<String, Object>> content = new ArrayList<>();
            content.add(Map.of("type", "text", "text", INSTRUCTION));
            content.add(Map.of("type", "text", "text", "ИЗОБРАЖЕНИЕ ИНТЕРЬЕРА:"));
            content.add(imagePart(generated));
            int sent = 0;
            for (Map<String, Object> product : products) {
                byte[] photo = download(String.valueOf(product.get("imageUrl")));
                if (photo == null || photo.length == 0) {
                    continue; // cannot be judged - stays in the list
                }
                content.add(Map.of("type", "text", "text", "ТОВАР id=" + product.get("productId")
                        + " (" + product.get("category") + ": " + shorten(String.valueOf(product.get("name"))) + "):"));
                content.add(imagePart(photo));
                sent++;
            }
            if (sent == 0) {
                return products;
            }

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("temperature", 0);
            body.put("messages", List.of(Map.of("role", "user", "content", content)));
            body.put("response_format", RESPONSE_FORMAT);
            body.put("provider", Map.of("require_parameters", true));

            JsonNode root = call(body);
            Map<String, Boolean> verdicts = parseVerdicts(root);
            log.info("Product visibility check: model={}, {} judged of {} sent, usage={}",
                    root.path("model").asText(null), verdicts.size(), sent, root.path("usage"));

            List<Map<String, Object>> visible = new ArrayList<>();
            List<Map<String, Object>> unknown = new ArrayList<>();
            List<Map<String, Object>> hidden = new ArrayList<>();
            for (Map<String, Object> product : products) {
                Map<String, Object> marked = new LinkedHashMap<>(product);
                Boolean verdict = verdicts.get(String.valueOf(product.get("productId")));
                if (verdict == null) {
                    unknown.add(marked); // not judged (missing from the answer / no photo): no flag
                } else {
                    marked.put(VISIBLE_KEY, verdict);
                    (verdict ? visible : hidden).add(marked);
                }
            }
            log.info("Product visibility: {} visible, {} not visible, {} not judged (all stay in the offer)",
                    visible.size(), hidden.size(), unknown.size());
            List<Map<String, Object>> ordered = new ArrayList<>(visible);
            ordered.addAll(unknown);
            ordered.addAll(hidden);
            return ordered;
        } catch (Exception e) {
            log.warn("Product visibility check failed, products stay unmarked: {}", e.getMessage());
            return products;
        }
    }

    private Map<String, Boolean> parseVerdicts(JsonNode root) throws Exception {
        JsonNode choices = root.get("choices");
        if (choices == null || !choices.isArray() || choices.isEmpty()) {
            throw new IllegalStateException("no choices in response");
        }
        JsonNode answer = objectMapper.readTree(choices.get(0).path("message").path("content").asText(""));
        Map<String, Boolean> verdicts = new LinkedHashMap<>();
        for (JsonNode item : answer.path("products")) {
            if (item.hasNonNull("id") && item.has("visible")) {
                verdicts.put(item.get("id").asText(), item.get("visible").asBoolean());
            }
        }
        return verdicts;
    }

    private JsonNode call(Map<String, Object> body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(chatCompletionsUrl))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();
        HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("OpenRouter returned status " + response.statusCode());
        }
        return objectMapper.readTree(response.body());
    }

    private byte[] download(String pathOrUrl) {
        try {
            if (pathOrUrl == null || pathOrUrl.isBlank() || "null".equals(pathOrUrl)) {
                return null;
            }
            if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
                return imageDownloader.download(pathOrUrl).bytes();
            }
            return storageService.download(pathOrUrl);
        } catch (Exception e) {
            log.warn("Product visibility check: cannot read image {}: {}", pathOrUrl, e.getMessage());
            return null;
        }
    }

    private static Map<String, Object> imagePart(byte[] bytes) {
        String mime = bytes.length > 3 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' ? "image/png" : "image/jpeg";
        return Map.of("type", "image_url",
                "image_url", Map.of("url", "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes)));
    }

    private static String shorten(String name) {
        return name.length() > 60 ? name.substring(0, 60) : name;
    }
}
