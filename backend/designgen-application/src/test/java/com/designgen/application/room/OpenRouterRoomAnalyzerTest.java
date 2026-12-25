package com.designgen.application.room;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.infrastructure.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

@DisplayName("OpenRouter room analyzer")
class OpenRouterRoomAnalyzerTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String VALID = "{\"roomType\":\"living_room\",\"windows\":[{\"wall\":\"left\",\"size\":\"large\"}],"
            + "\"doors\":[],\"existing\":[{\"category\":\"sofa\",\"wall\":\"back\",\"frameShare\":\"large\"},"
            + "{\"category\":\"cabinet\",\"wall\":\"right\",\"frameShare\":\"large\"}],"
            + "\"freeFloor\":[{\"zone\":\"front-left\",\"size\":\"medium\"}],\"freeWall\":[{\"wall\":\"back\",\"size\":\"medium\"}],"
            + "\"note\":\"ok\"}";

    private HttpServer server;
    private final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    private final AtomicInteger count = new AtomicInteger();
    /** decides the answer for a request given the width of the image it carries */
    private volatile java.util.function.IntFunction<String> answerForWidth = w -> VALID;
    private StorageService storage;
    private OpenRouterRoomAnalyzer analyzer;
    private byte[] photo;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            count.incrementAndGet();
            JsonNode req = JSON.readTree(exchange.getRequestBody().readAllBytes());
            requests.add(req);
            int width = widthOf(req);
            String content = answerForWidth.apply(width);
            byte[] body = JSON.writeValueAsBytes(Map.of("id", "gen-1", "model", "google/gemini-2.5-flash-lite",
                    "usage", Map.of("cost", 0.0003),
                    "choices", List.of(Map.of("message", Map.of("content", content)))));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        BufferedImage img = new BufferedImage(2000, 1000, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        photo = out.toByteArray();

        storage = mock(StorageService.class);
        when(storage.download("uploads/u/room.jpg")).thenReturn(photo);
        analyzer = newAnalyzer(noRedis());
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<StringRedisTemplate> noRedis() {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private OpenRouterRoomAnalyzer newAnalyzer(ObjectProvider<StringRedisTemplate> redis) {
        OpenRouterRoomAnalyzer a = new OpenRouterRoomAnalyzer(storage, JSON, redis);
        ReflectionTestUtils.setField(a, "apiKey", "test-key");
        ReflectionTestUtils.setField(a, "model", "google/gemini-2.5-flash-lite");
        ReflectionTestUtils.setField(a, "chatCompletionsUrl",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions");
        return a;
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private static int widthOf(JsonNode request) {
        try {
            for (JsonNode part : request.path("messages").get(0).path("content")) {
                if ("image_url".equals(part.path("type").asText())) {
                    String url = part.path("image_url").path("url").asText();
                    byte[] bytes = Base64.getDecoder().decode(url.substring(url.indexOf(',') + 1));
                    return ImageIO.read(new ByteArrayInputStream(bytes)).getWidth();
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return -1;
    }

    @Test
    @DisplayName("three analyses at 1280/960/640 px with a strict schema, max_tokens and require_parameters; merged")
    void threeVotesMerged() {
        RoomAnalysis result = analyzer.analyze(photo).orElseThrow();

        assertThat(count.get()).isEqualTo(3);
        assertThat(requests).extracting(OpenRouterRoomAnalyzerTest::widthOf).containsExactlyInAnyOrder(1280, 960, 640);
        JsonNode req = requests.get(0);
        assertThat(req.path("model").asText()).isEqualTo("google/gemini-2.5-flash-lite");
        assertThat(req.path("temperature").asInt(-1)).isZero();
        assertThat(req.path("max_tokens").asInt()).isEqualTo(1500);
        assertThat(req.path("response_format").path("type").asText()).isEqualTo("json_schema");
        assertThat(req.path("response_format").path("json_schema").path("strict").asBoolean()).isTrue();
        assertThat(req.path("provider").path("require_parameters").asBoolean()).isTrue();

        assertThat(result.windowWalls()).containsExactly("left");
        assertThat(result.wallsOf("sofa")).containsExactly("back");
        assertThat(result.wallsOf("storage")).containsExactly("right");
    }

    @Test
    @DisplayName("a garbage/truncated answer is retried once and then counts as a missing vote; two good votes are enough")
    void oneBrokenVoteStillReachesConsensus() {
        answerForWidth = w -> w == 640 ? "{\"roomType\":\"living_room\",\"windows\":[{\"wall\":\"le" : VALID;

        assertThat(analyzer.analyze(photo)).isPresent();
        assertThat(count.get()).isEqualTo(4); // 1280 and 960 once each, the broken 640 px call twice (one retry)
    }

    @Test
    @DisplayName("fewer than two usable votes give no analysis")
    void tooFewVotes() {
        answerForWidth = w -> w == 1280 ? VALID : "not json";

        assertThat(analyzer.analyze(photo)).isEmpty();
    }

    @Test
    @DisplayName("an undecodable image or a missing key gives no analysis and no request")
    void noopCases() {
        assertThat(analyzer.analyze(new byte[] {1, 2, 3})).isEmpty();
        ReflectionTestUtils.setField(analyzer, "apiKey", "");
        assertThat(analyzer.analyze(photo)).isEmpty();
        assertThat(analyzer.analyzeStored("uploads/u/room.jpg")).isEmpty();
        assertThat(count.get()).isZero();
    }

    @Test
    @DisplayName("analysis of an uploaded photo is cached in Redis as JSON: the second call makes no requests")
    @SuppressWarnings("unchecked")
    void cachedPerStoragePath() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(ops);
        java.util.concurrent.ConcurrentHashMap<String, String> store = new java.util.concurrent.ConcurrentHashMap<>();
        when(ops.get(anyString())).thenAnswer(i -> store.get(i.getArgument(0)));
        org.mockito.Mockito.doAnswer(i -> { store.put(i.getArgument(0), i.getArgument(1)); return null; })
                .when(ops).set(anyString(), anyString(), any(Duration.class));
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(template);
        OpenRouterRoomAnalyzer cached = newAnalyzer(provider);

        assertThat(cached.analyzeStored("uploads/u/room.jpg")).isPresent();
        int afterFirst = count.get();
        assertThat(afterFirst).isEqualTo(3);
        assertThat(cached.analyzeStored("uploads/u/room.jpg")).isPresent();

        assertThat(count.get()).isEqualTo(afterFirst);
        verify(ops).set(eq("room-analysis:v1:uploads/u/room.jpg"), anyString(), eq(Duration.ofHours(24)));
        assertThat(store.get("room-analysis:v1:uploads/u/room.jpg")).contains("\"roomType\"");
    }
}
