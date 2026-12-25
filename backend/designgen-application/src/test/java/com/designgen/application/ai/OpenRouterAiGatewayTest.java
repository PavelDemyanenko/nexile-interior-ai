package com.designgen.application.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.designgen.domain.model.Product;
import com.designgen.domain.model.Resolution;
import com.designgen.infrastructure.storage.DownloadedImage;
import com.designgen.infrastructure.storage.ImageDownloader;
import com.designgen.infrastructure.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

/**
 * Unit coverage for the OpenRouter FAST-path adapter, following the same real-local-HTTP-server
 * pattern as {@code HttpImageDownloaderTest} rather than mocking {@code HttpClient} directly -
 * exercises the actual request serialization and response parsing end to end.
 */
class OpenRouterAiGatewayTest {

    private HttpServer server;
    private OpenRouterAiGateway gateway;
    private StorageService storageService;
    private ImageDownloader imageDownloader;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile String lastRequestBody;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        storageService = mock(StorageService.class);
        imageDownloader = mock(ImageDownloader.class);
        gateway = new OpenRouterAiGateway(storageService, imageDownloader, objectMapper);
        ReflectionTestUtils.setField(gateway, "apiKey", "test-key");
        ReflectionTestUtils.setField(gateway, "model", "google/gemini-3-pro-image-preview");
        ReflectionTestUtils.setField(gateway, "chatCompletionsUrl",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/chat");
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private void serveChatCompletions(int status, String responseJson) {
        serveChatCompletionsSequence(List.of(responseJson), status);
    }

    /** Returns each response in order for successive requests, repeating the last one if more requests arrive. */
    private void serveChatCompletionsSequence(List<String> responseBodies, int status) {
        java.util.concurrent.atomic.AtomicInteger callCount = new java.util.concurrent.atomic.AtomicInteger(0);
        server.createContext("/chat", exchange -> {
            try (InputStream is = exchange.getRequestBody(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                is.transferTo(bos);
                lastRequestBody = bos.toString(StandardCharsets.UTF_8);
            }
            int index = Math.min(callCount.getAndIncrement(), responseBodies.size() - 1);
            byte[] body = responseBodies.get(index).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        requestCount = callCount;
    }

    private java.util.concurrent.atomic.AtomicInteger requestCount;

    /** A real, decodable JPEG of the given pixel dimensions - needed for resolveAspectRatio, unlike the placeholder {1,2,3,4}/{9,9} byte arrays used elsewhere. */
    private byte[] realJpegBytes(int width, int height) throws IOException {
        java.awt.image.BufferedImage image =
                new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }

    private String fakeImageDataUrl() {
        return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(new byte[] {1, 2, 3, 4});
    }

    private String successResponseJson(String content, String imageDataUrl) throws IOException {
        Map<String, Object> message = Map.of(
                "role", "assistant",
                "content", content,
                "images", List.of(Map.of("type", "image_url", "image_url", Map.of("url", imageDataUrl))));
        Map<String, Object> choice = Map.of("index", 0, "message", message);
        Map<String, Object> root = Map.of("choices", List.of(choice));
        return objectMapper.writeValueAsString(root);
    }

    /** No "images" field at all - reproduces gemini-3.1-flash-image's observed no-image-but-finish_reason=stop response. */
    private String textOnlyResponseJson(String content) throws IOException {
        Map<String, Object> message = Map.of("role", "assistant", "content", content);
        Map<String, Object> choice = Map.of("index", 0, "message", message, "finish_reason", "stop");
        Map<String, Object> root = Map.of("choices", List.of(choice));
        return objectMapper.writeValueAsString(root);
    }

    @Test
    void generateDesignReturnsDecodedImageAndFenceStrippedDescription() throws IOException {
        String fencedJson = "```json\n{\"style\":\"Scandinavian\",\"items\":[\"sofa\"]}\n```";
        serveChatCompletions(200, successResponseJson(fencedJson, fakeImageDataUrl()));

        AiGateway.GenerationResult result = gateway.generateDesign(
                new AiGateway.GenerationRequest("Design a living room", 0.9f, null));

        assertThat(result.imageBytes()).isEqualTo(new byte[] {1, 2, 3, 4});
        assertThat(result.description()).isEqualTo("{\"style\":\"Scandinavian\",\"items\":[\"sofa\"]}");
    }

    @Test
    void generateDesignSendsResolutionAndModalitiesInRequestBody() throws IOException {
        serveChatCompletions(200, successResponseJson("{}", fakeImageDataUrl()));

        // "custom/model" here mimics what ImageGenerationTool actually always passes in
        // production (its own spring.ai.model.image, e.g. "gemini-2.5-flash-image" - a bare name
        // meant for GoogleGenAiGateway, not a valid OpenRouter slug) - generateDesign must ignore
        // it and always use its own configured `model` field instead.
        gateway.generateDesign(new AiGateway.GenerationRequest(
                "Design a living room", 0.7f, "custom/model", null, null, null, Resolution.RES_1K));

        JsonNode sent = objectMapper.readTree(lastRequestBody);
        assertThat(sent.get("model").asText()).isEqualTo("google/gemini-3-pro-image-preview");
        assertThat(sent.get("modalities")).extracting(JsonNode::asText).containsExactly("image", "text");
        assertThat(sent.get("image_config").get("resolution").asText()).isEqualTo("1K");
        assertThat(sent.get("temperature").floatValue()).isEqualTo(0.7f);
        // Confirmed live: the real system prompt's much richer JSON schema (products/
        // colorPalette/keyElements, not just this class's minimal one) combined with a 2K image
        // reliably exhausted a smaller budget, silently returning text with no image at all.
        assertThat(sent.get("max_tokens").asInt()).isEqualTo(16384);
    }

    @Test
    void generateDesignUsesTheSameModelRegardlessOfResolution() throws IOException {
        serveChatCompletions(200, successResponseJson("{}", fakeImageDataUrl()));

        // Confirmed live: google/gemini-3.1-flash-image (the cheaper model this used to default
        // to at 1K) frequently completes with finish_reason=stop and no image at all, at every
        // resolution, once ~9 reference images are attached (room photo + up to 8 hybrid RAG
        // anchor/context products) - proven NOT to be a provider-routing artifact (pinning
        // provider.only=["google-ai-studio"] still failed), while
        // google/gemini-3-pro-image-preview succeeded on the first try every time tested. So
        // every resolution now routes to the same (pro) model - this guards against
        // reintroducing a resolution-based branch.
        gateway.generateDesign(new AiGateway.GenerationRequest(
                "Design a living room", 0.7f, "custom/model", null, null, null, Resolution.RES_4K));

        JsonNode sent = objectMapper.readTree(lastRequestBody);
        assertThat(sent.get("model").asText()).isEqualTo("google/gemini-3-pro-image-preview");
        assertThat(sent.get("image_config").get("resolution").asText()).isEqualTo("4K");
    }

    @Test
    void generateDesignAttachesRoomPhotoAndCapsAnchorAndContextImages() throws IOException {
        serveChatCompletions(200, successResponseJson("{}", fakeImageDataUrl()));
        when(storageService.download("rooms/user1/photo.png")).thenReturn(new byte[] {9, 9});
        when(imageDownloader.download(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(new DownloadedImage(new byte[] {5, 5}, "image/png"));

        List<Product> anchors = List.of(
                productWithImage("a1"), productWithImage("a2"), productWithImage("a3"), productWithImage("a4"));
        List<Product> contexts = List.of(
                productWithImage("c1"), productWithImage("c2"), productWithImage("c3"),
                productWithImage("c4"), productWithImage("c5"), productWithImage("c6"));

        gateway.generateDesign(new AiGateway.GenerationRequest(
                "Design a living room", 0.9f, null,
                new HybridPromptContext(anchors, contexts, null),
                null, "rooms/user1/photo.png", null));

        JsonNode sent = objectMapper.readTree(lastRequestBody);
        JsonNode userContent = sent.get("messages").get(0).get("content");
        long imageParts = 0;
        for (JsonNode part : userContent) {
            if ("image_url".equals(part.get("type").asText())) imageParts++;
        }
        // 1 room photo + 3 anchors (capped from 4) + 5 context products (capped from 6) = 9
        assertThat(imageParts).isEqualTo(9);

        // Each image must be preceded by a text caption distinguishing its role - without this,
        // the model tends to treat every attached image as equal-weight style inspiration and
        // generates an unrelated room instead of editing the actual uploaded photo.
        String allText = objectMapper.writeValueAsString(userContent);
        assertThat(allText).contains("ROOM PHOTO");
        assertThat(allText).contains("Reference furniture product");
        assertThat(allText).contains("Reference decor/accessory product");
        // Product listing photos (e.g. from a marketplace) can carry seller-added marketing
        // text/badges baked into the image itself - the model must be told not to copy those
        // into the generated design.
        assertThat(allText).contains("marketing text, price badges");
    }

    @Test
    void generateDesignWordsEachReferenceCaptionByItsRole() throws IOException {
        serveChatCompletions(200, successResponseJson("{}", fakeImageDataUrl()));
        when(storageService.download("rooms/user1/photo.png")).thenReturn(new byte[] {9, 9});
        when(imageDownloader.download(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(new DownloadedImage(new byte[] {5, 5}, "image/png"));
        Product sofa = productWithImage("sofa1");
        Product armchair = productWithImage("arm1");
        Product lamp = productWithImage("lamp1");
        java.util.Map<String, SlotAssignment> roles = java.util.Map.of(
                "sofa1", new SlotAssignment(RefRole.REPLACE, "sofa", null),
                "arm1", new SlotAssignment(RefRole.ADD, "armchair", "front-left"),
                "lamp1", new SlotAssignment(RefRole.DECOR, "lighting", null));

        gateway.generateDesign(new AiGateway.GenerationRequest(
                "Design a living room", 0.9f, null,
                new HybridPromptContext(List.of(sofa, armchair), List.of(lamp), null, List.of(), roles),
                null, "rooms/user1/photo.png", null));

        String allText = objectMapper.writeValueAsString(
                objectMapper.readTree(lastRequestBody).get("messages").get(0).get("content"));
        assertThat(allText).contains("RESTYLE the room's EXISTING sofa");
        assertThat(allText).contains("keeping it exactly where it is");
        assertThat(allText).contains("ADD one armchair");
        assertThat(allText).contains("the front-left of the room (nearest the camera, left side)");
        assertThat(allText).contains("Reference decor/accessory product"); // decor keeps the legacy wording
        assertThat(allText).doesNotContain("Reference furniture product"); // no legacy anchor caption when roles exist
    }

    @Test
    void generateDesignKeepsLegacyCaptionsWithoutRoles() throws IOException {
        serveChatCompletions(200, successResponseJson("{}", fakeImageDataUrl()));
        when(storageService.download("rooms/user1/photo.png")).thenReturn(new byte[] {9, 9});
        when(imageDownloader.download(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(new DownloadedImage(new byte[] {5, 5}, "image/png"));

        gateway.generateDesign(new AiGateway.GenerationRequest(
                "Design a living room", 0.9f, null,
                new HybridPromptContext(List.of(productWithImage("a1")), List.of(), null),
                null, "rooms/user1/photo.png", null));

        String allText = objectMapper.writeValueAsString(
                objectMapper.readTree(lastRequestBody).get("messages").get(0).get("content"));
        assertThat(allText).contains("Reference furniture product").doesNotContain("RESTYLE");
    }

    @Test
    void generateDesignResolvesAspectRatioFromRoomPhotoRealDimensions() throws IOException {
        serveChatCompletions(200, successResponseJson("{}", fakeImageDataUrl()));
        // 1600x900 = 16:9 exactly - a real, decodable JPEG so resolveAspectRatio can read its size.
        when(storageService.download("rooms/user1/photo.jpg")).thenReturn(realJpegBytes(1600, 900));

        gateway.generateDesign(new AiGateway.GenerationRequest(
                "Design a living room", 0.9f, null, null, null, "rooms/user1/photo.jpg", Resolution.RES_2K));

        JsonNode sent = objectMapper.readTree(lastRequestBody);
        assertThat(sent.get("image_config").get("aspect_ratio").asText()).isEqualTo("16:9");
        assertThat(sent.get("image_config").get("resolution").asText()).isEqualTo("2K");
    }

    @Test
    void generateDesignThrowsWhenApiKeyMissing() {
        ReflectionTestUtils.setField(gateway, "apiKey", "");

        assertThatThrownBy(() -> gateway.generateDesign(new AiGateway.GenerationRequest("prompt", 0.9f, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("openrouter.api-key");
    }

    @Test
    void generateDesignThrowsOnNonOkStatus() {
        serveChatCompletions(500, "{\"error\":\"boom\"}");

        assertThatThrownBy(() -> gateway.generateDesign(new AiGateway.GenerationRequest("prompt", 0.9f, null)))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("500");
    }

    private byte[] noisyJpeg(int width, int height) throws IOException {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.util.Random rnd = new java.util.Random(7);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                img.setRGB(x, y, rnd.nextInt(0xFFFFFF));
            }
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(img, "jpg", bos);
        return bos.toByteArray();
    }

    @Test
    void shrinkRoomPhotoReducesAHugeCameraShot() throws IOException {
        byte[] huge = noisyJpeg(3600, 2400);
        assertThat(huge.length).isGreaterThan(OpenRouterAiGateway.ROOM_PHOTO_MAX_BYTES);

        byte[] shrunk = OpenRouterAiGateway.shrinkRoomPhoto(huge);

        assertThat(shrunk.length).isLessThan(huge.length);
        java.awt.image.BufferedImage out = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(shrunk));
        assertThat(Math.max(out.getWidth(), out.getHeight())).isEqualTo(OpenRouterAiGateway.ROOM_PHOTO_MAX_SIDE);
        // proportions (3:2) are kept
        assertThat((double) out.getWidth() / out.getHeight()).isBetween(1.49, 1.51);
    }

    @Test
    void shrinkRoomPhotoLeavesSmallPhotosAndGarbageAlone() throws IOException {
        byte[] small = realJpegBytes(800, 600);
        assertThat(OpenRouterAiGateway.shrinkRoomPhoto(small)).isSameAs(small);

        byte[] garbage = {1, 2, 3, 4};
        assertThat(OpenRouterAiGateway.shrinkRoomPhoto(garbage)).isSameAs(garbage);
    }

    @Test
    void generateDesignRetriesTransientProviderErrors() throws IOException {
        gateway.setTransientRetryDelayMs(0);
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        String ok = successResponseJson("{}", fakeImageDataUrl());
        server.createContext("/chat", exchange -> {
            exchange.getRequestBody().readAllBytes();
            boolean fail = calls.getAndIncrement() < 2;
            byte[] body = (fail ? "{\"error\":{\"message\":\"Provider returned error\",\"code\":503}}" : ok)
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(fail ? 503 : 200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        AiGateway.GenerationResult result = gateway.generateDesign(
                new AiGateway.GenerationRequest("Design a living room", 0.9f, null));

        assertThat(result.imageBytes()).isEqualTo(new byte[] {1, 2, 3, 4});
        assertThat(calls.get()).isEqualTo(3);
    }

    @Test
    void generateDesignGivesUpAfterThreeTransientErrors() {
        gateway.setTransientRetryDelayMs(0);
        serveChatCompletions(503, "{\"error\":\"overloaded\"}");

        assertThatThrownBy(() -> gateway.generateDesign(new AiGateway.GenerationRequest("prompt", 0.9f, null)))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("503");
        assertThat(requestCount.get()).isEqualTo(3);
    }

    @Test
    void generateDesignRetriesWhenFirstAttemptReturnsNoImage() throws IOException {
        serveChatCompletionsSequence(
                List.of(textOnlyResponseJson("no image this time"), successResponseJson("{}", fakeImageDataUrl())),
                200);

        AiGateway.GenerationResult result = gateway.generateDesign(
                new AiGateway.GenerationRequest("Design a living room", 0.9f, null));

        assertThat(result.imageBytes()).isEqualTo(new byte[] {1, 2, 3, 4});
        assertThat(requestCount.get()).isEqualTo(2);
    }

    @Test
    void generateDesignGivesUpAfterMaxAttemptsAllReturnNoImage() throws IOException {
        serveChatCompletionsSequence(List.of(textOnlyResponseJson("still no image")), 200);

        AiGateway.GenerationResult result = gateway.generateDesign(
                new AiGateway.GenerationRequest("Design a living room", 0.9f, null));

        assertThat(result.imageBytes()).isNull();
        assertThat(result.description()).isEqualTo("still no image");
        assertThat(requestCount.get()).isEqualTo(3);
    }

    @Test
    void submitBatchAndCheckBatchJobAreUnsupported() {
        assertThatThrownBy(() -> gateway.submitBatch(new AiGateway.BatchRequest(null, List.of(), null, null, 0.9f, null)))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> gateway.checkBatchJob("job-1"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    private Product productWithImage(String id) {
        return Product.builder().productId(id).name(id).imageUrl("https://cdn.example.com/" + id + ".jpg").build();
    }
}
