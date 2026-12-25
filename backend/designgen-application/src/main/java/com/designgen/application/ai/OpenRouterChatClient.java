package com.designgen.application.ai;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Minimal OpenRouter chat-completions client for the small helper calls (vision analyses): one POST, status check,
 * JSON body back. {@link OpenRouterAiGateway} keeps its own copy of this on purpose (image generation has different
 * timeouts and retry rules).
 */
public final class OpenRouterChatClient {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final ObjectMapper objectMapper;
    private final String url;
    private final String apiKey;
    private final Duration timeout;

    public OpenRouterChatClient(ObjectMapper objectMapper, String url, String apiKey, Duration timeout) {
        this.objectMapper = objectMapper;
        this.url = url;
        this.apiKey = apiKey;
        this.timeout = timeout;
    }

    /** @return the parsed response body; throws on transport errors and on any status other than 200 */
    public JsonNode call(Map<String, Object> body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();
        HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IOException("OpenRouter returned status " + response.statusCode());
        }
        return objectMapper.readTree(response.body());
    }

    /** {@code content} part with an inline image; PNG is recognised by its magic bytes, everything else is sent as JPEG. */
    public static Map<String, Object> imagePart(byte[] bytes) {
        String mime = bytes.length > 3 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' ? "image/png" : "image/jpeg";
        return Map.of("type", "image_url",
                "image_url", Map.of("url", "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes)));
    }
}
