package com.designgen.application.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.infrastructure.storage.ImageDownloader;
import com.designgen.infrastructure.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

@DisplayName("Product visibility check against the generated picture")
class OpenRouterProductVisibilityCheckerTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private HttpServer server;
    private StorageService storage;
    private OpenRouterProductVisibilityChecker checker;
    private final AtomicReference<JsonNode> lastRequest = new AtomicReference<>();
    private final AtomicInteger requests = new AtomicInteger();
    private volatile int status = 200;
    private volatile String answer = "{\"products\":[]}";

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            lastRequest.set(JSON.readTree(exchange.getRequestBody().readAllBytes()));
            String body = JSON.writeValueAsString(Map.of(
                    "id", "gen-1", "model", "google/gemini-2.5-flash-lite",
                    "usage", Map.of("prompt_tokens", 2700, "completion_tokens", 400, "cost", 0.00045),
                    "choices", List.of(Map.of("message", Map.of("content", answer)))));
            byte[] bytes = (status == 200 ? body : "{\"error\":\"boom\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        storage = mock(StorageService.class);
        when(storage.download(anyString())).thenReturn(new byte[] {1, 2, 3, 4});
        checker = new OpenRouterProductVisibilityChecker(storage, mock(ImageDownloader.class), JSON);
        ReflectionTestUtils.setField(checker, "apiKey", "test-key");
        ReflectionTestUtils.setField(checker, "model", "google/gemini-2.5-flash-lite");
        ReflectionTestUtils.setField(checker, "chatCompletionsUrl",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions");
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private static Map<String, Object> product(String id) {
        return Map.of("productId", id, "name", "Товар " + id, "category", "lighting", "imageUrl", "products/" + id + ".jpg");
    }

    private static String verdicts(Object... idVisible) {
        StringBuilder sb = new StringBuilder("{\"products\":[");
        for (int i = 0; i < idVisible.length; i += 2) {
            if (i > 0) sb.append(',');
            sb.append("{\"id\":\"").append(idVisible[i]).append("\",\"visible\":").append(idVisible[i + 1])
                    .append(",\"evidence\":\"x\"}");
        }
        return sb.append("]}").toString();
    }

    private static List<Object> ids(List<Map<String, Object>> products) {
        return products.stream().map(p -> p.get("productId")).toList();
    }

    @Test
    @DisplayName("marks each product visible or not, never removes one, puts the visible ones first; request is strict JSON")
    void marksAndOrders() {
        answer = verdicts("a", true, "b", false, "c", true);
        List<Map<String, Object>> input = List.of(product("a"), product("b"), product("c"));

        List<Map<String, Object>> result = checker.annotate("generated/x.png", input);

        assertThat(ids(result)).containsExactly("a", "c", "b");
        assertThat(result.get(0)).containsEntry("visibleInImage", true);
        assertThat(result.get(1)).containsEntry("visibleInImage", true);
        assertThat(result.get(2)).containsEntry("visibleInImage", false);
        assertThat(input.get(0)).doesNotContainKey("visibleInImage"); // inputs are not mutated
        JsonNode req = lastRequest.get();
        assertThat(req.path("model").asText()).isEqualTo("google/gemini-2.5-flash-lite");
        assertThat(req.path("temperature").asInt(-1)).isZero();
        assertThat(req.path("response_format").path("type").asText()).isEqualTo("json_schema");
        assertThat(req.path("response_format").path("json_schema").path("strict").asBoolean()).isTrue();
        assertThat(req.path("provider").path("require_parameters").asBoolean()).isTrue();
        long images = 0;
        for (JsonNode part : req.path("messages").get(0).path("content")) {
            if ("image_url".equals(part.path("type").asText())) images++;
        }
        assertThat(images).isEqualTo(4); // the picture + 3 products
    }

    @Test
    @DisplayName("a product missing from the answer is not judged: no flag, listed between visible and not visible")
    void missingFromAnswerIsUnmarked() {
        answer = verdicts("a", false, "b", true); // "c" omitted (seen with gemini-2.5-flash-lite)

        List<Map<String, Object>> result = checker.annotate("generated/x.png",
                List.of(product("a"), product("b"), product("c")));

        assertThat(ids(result)).containsExactly("b", "c", "a");
        assertThat(result.get(1)).doesNotContainKey("visibleInImage");
    }

    @Test
    @DisplayName("even when nothing is judged visible every product stays, all marked not visible")
    void noneVisibleKeepsAllMarked() {
        answer = verdicts("a", false, "b", false);

        List<Map<String, Object>> result = checker.annotate("generated/x.png", List.of(product("a"), product("b")));

        assertThat(ids(result)).containsExactly("a", "b");
        assertThat(result).allSatisfy(p -> assertThat(p).containsEntry("visibleInImage", false));
    }

    @Test
    @DisplayName("HTTP error, garbage answer or unreadable picture leave the products exactly as they were")
    void failuresLeaveProductsAlone() {
        List<Map<String, Object>> products = List.of(product("a"), product("b"));

        status = 500;
        assertThat(checker.annotate("generated/x.png", products)).isEqualTo(products);

        status = 200;
        answer = "not json at all";
        assertThat(checker.annotate("generated/x.png", products)).isEqualTo(products);

        when(storage.download("generated/x.png")).thenReturn(null);
        int before = requests.get();
        assertThat(checker.annotate("generated/x.png", products)).isEqualTo(products);
        assertThat(requests.get()).isEqualTo(before); // no request without the picture
    }

    @Test
    @DisplayName("a product whose photo cannot be read is not judged and not sent")
    void unreadablePhotoIsUnmarked() {
        when(storage.download("products/b.jpg")).thenThrow(new RuntimeException("missing"));
        answer = verdicts("a", false, "c", true);

        List<Map<String, Object>> result = checker.annotate("generated/x.png",
                List.of(product("a"), product("b"), product("c")));

        assertThat(ids(result)).containsExactly("c", "b", "a");
        assertThat(result.get(1)).doesNotContainKey("visibleInImage");
    }

    @Test
    @DisplayName("without an API key or products there is no request")
    void noopCases() {
        List<Map<String, Object>> products = List.of(product("a"));
        ReflectionTestUtils.setField(checker, "apiKey", "");
        assertThat(checker.annotate("generated/x.png", products)).isEqualTo(products);
        ReflectionTestUtils.setField(checker, "apiKey", "k");
        assertThat(checker.annotate("generated/x.png", List.of())).isEmpty();
        assertThat(requests.get()).isZero();
    }
}
