package com.designgen.application.ai;

import java.io.IOException;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.designgen.domain.model.Product;
import com.designgen.domain.model.Resolution;
import com.designgen.infrastructure.storage.ImageDownloader;
import com.designgen.infrastructure.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Alternate {@link AiGateway} adapter for the FAST path, using OpenRouter's chat-completions API
 * against {@code google/gemini-3-pro-image-preview} (a.k.a. "Nano Banana Pro") instead of calling
 * Google's API directly. Active only when {@code llm.provider=openrouter} - a config-switchable
 * alternative to {@link GoogleGenAiGateway}, which stays untouched and remains the default. Meant
 * to be used while Google Cloud Billing can't be connected from this account (blocking the Batch
 * API specifically), for the simple synchronous FAST calls that still work via Google's own AI
 * Studio key - OpenRouter is an interim path to the *same* underlying model via a provider whose
 * billing can be reached from here.
 *
 * <p>Uses the standard {@code /api/v1/chat/completions} endpoint (not the also-available
 * {@code /api/v1/images} one) with {@code modalities: ["image","text"]} - confirmed
 * experimentally that this single call returns both the generated image
 * ({@code message.images[0].image_url.url}, a base64 data URL) and a text response
 * ({@code message.content}) in the same response, when the prompt asks for one. The plain
 * {@code /api/v1/images} endpoint, by contrast, returns only {@code data[].b64_json} - no text
 * field at all, even when explicitly asked for one in the prompt - so it cannot produce the
 * {@code style}/{@code items} description {@link com.designgen.application.tools.ImageGenerationTool}
 * uses for product matching without a second call. Reference images (room photo, anchor and
 * context products) are attached the same way: additional {@code image_url} content parts in the
 * user message, as base64 data URLs - OpenRouter accepts up to 14 per request.
 */
@Slf4j
@Component("rawAiGateway")
@ConditionalOnProperty(name = "llm.provider", havingValue = "openrouter")
@RequiredArgsConstructor
public class OpenRouterAiGateway implements AiGateway {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(90);
    private static final int MAX_ANCHOR_IMAGES = 3;
    private static final int MAX_CONTEXT_IMAGES = 5;
    /** Retries a request that completed with no image at all - see generateDesign for why. */
    private static final int MAX_IMAGE_ATTEMPTS = 3;
    /** Attempts per request for transient upstream errors (502/503/504). */
    private static final int MAX_TRANSIENT_ATTEMPTS = 3;

    /** Pause between attempts after a transient upstream error; package-private so tests need not wait. */
    private long transientRetryDelayMs = 6000;

    void setTransientRetryDelayMs(long millis) {
        this.transientRetryDelayMs = millis;
    }

    // Deliberately does NOT define its own description/style JSON schema - the system prompt
    // (PromptConstants.IMAGE_SYSTEM_PROMPT, passed as request.systemPrompt()) already specifies
    // one, in Russian, matching the product catalog's own style taxonomy. A separate, English,
    // looser schema here competed with it - confirmed live: the model answered with
    // "style": "interior photography" (matching nothing in the catalog). No longer asks for an
    // "items" field either: the "products to buy" list is now built deterministically from the
    // same anchor/context products already attached below as image references
    // (ImageGenerationTool.setPresetSlug), not reverse-matched from the model's own free-text
    // description - so there's nothing left that reads an "items" array from this response.

    // Room preservation is stated as taking priority over literally including a reference
    // product, since the two goals compete for the model's attention - confirmed live: making
    // ANCHOR/CONTEXT_PRODUCT_CAPTION mandatory ("MUST literally include") got the referenced
    // product drawn correctly on the pro model, but the same generation also redesigned the
    // room's whole layout (different window/door/furniture placement) instead of editing the
    // uploaded photo. This priority phrase is an experiment, not a guaranteed fix - the room
    // still isn't guaranteed to survive, and gemini-3.1-flash-image (1K) doesn't reliably follow
    // this kind of conditional instruction regardless of wording (confirmed live).
    private static final String ROOM_PHOTO_INSTRUCTION =
            "\n\nA photo of the actual room is attached below, labeled \"ROOM PHOTO\". Use it as "
                    + "the base for the redesign - preserve its architecture, wall/window/door "
                    + "positions and camera angle. Keep the existing large furniture (sofa, "
                    + "wardrobe, tables) where it is: restyle finishes, colors, materials, "
                    + "lighting and decor, but do not remove or rearrange the room's main "
                    + "furniture. Do not invent a different room. This takes "
                    + "priority over including any reference product below - if a reference item "
                    + "would require altering the room's architecture or layout to fit, adapt the "
                    + "item's placement, not the room.";

    private static final String PRODUCT_PHOTO_DISCLAIMER =
            " This is a marketplace listing photo and may have marketing text, price badges, "
                    + "stickers, arrows or promotional graphics overlaid by the seller - those are "
                    + "part of the listing, not the room. Ignore all overlaid text/graphics entirely; "
                    + "use only the product's actual shape, color and material as a style reference, "
                    + "and never reproduce any text, badge, sticker or graphic from this photo in the "
                    + "generated image.";

    private static final String ROOM_PHOTO_CAPTION =
            "ROOM PHOTO (the actual room to redesign - preserve its architecture and layout):";
    // Deliberately mandatory, not "try to feature a similar item"/"optional styling inspiration"
    // (the previous wording) - these exact anchor/context products are what gets shown to the
    // user as "products from this design" (ImageGenerationTool.setPresetSlug), so the generated
    // design should actually contain them for the list to be honest. Confirmed live with the old
    // wording: gemini-3.1-flash-image drew a completely different chandelier (a single black/gold
    // pendant) than the attached anchor/context photo (a 6-bulb black spider chandelier) - the
    // model treated "optional inspiration" literally. Confirmed live with the new mandatory
    // wording on the pro model: the referenced product now gets drawn correctly, but this can
    // come at the cost of room fidelity - see ROOM_PHOTO_INSTRUCTION's priority phrase above.
    private static final String ANCHOR_PRODUCT_CAPTION =
            "Reference furniture product - you MUST literally include this exact item in the "
                    + "generated design (same shape, color and material), placed appropriately in "
                    + "the room. Do not invent a different piece for this role."
                    + PRODUCT_PHOTO_DISCLAIMER;
    private static final String CONTEXT_PRODUCT_CAPTION =
            "Reference decor/accessory product - you MUST literally include this exact item in the "
                    + "generated design (same shape, color and material), placed appropriately in "
                    + "the room. Do not invent a different piece for this role."
                    + PRODUCT_PHOTO_DISCLAIMER;

    private static final Map<String, String> ZONE_TEXT = Map.of(
            "front-left", "the front-left of the room (nearest the camera, left side)",
            "front-right", "the front-right of the room (nearest the camera, right side)",
            "front-center", "the front-center of the room (nearest the camera, in the middle)",
            "back-left", "the back-left of the room (far from the camera, left side)",
            "back-right", "the back-right of the room (far from the camera, right side)",
            "left", "the left side of the room",
            "right", "the right side of the room",
            "center", "the middle of the room");

    /**
     * Caption of one reference photo by the role the product plays (see {@link RefRole}): restyle the existing piece in
     * place, add a new one in a free zone, or the decor wording. Without a role (no room analysis) the legacy caption
     * is used unchanged.
     */
    static String captionFor(Product product, Map<String, SlotAssignment> roles, String legacyCaption) {
        SlotAssignment slot = roles == null ? null : roles.get(product.getProductId());
        if (slot == null) {
            return legacyCaption;
        }
        String category = slot.category() == null ? "item" : slot.category();
        return switch (slot.role()) {
            case REPLACE -> "Reference " + category + " - RESTYLE the room's EXISTING " + category
                    + " to look like this one (same shape, color and material), keeping it exactly where it is in the "
                    + "ROOM PHOTO: same position, size and orientation. Do NOT add a second one and do not move it."
                    + PRODUCT_PHOTO_DISCLAIMER;
            case ADD -> "Reference " + category + " - ADD one " + category
                    + " like this one (same shape, color and material) on the free floor at "
                    + ZONE_TEXT.getOrDefault(slot.zone(), "a free area of the room")
                    + ", without blocking the passage. Do NOT move, remove or change any existing item to make room for it."
                    + PRODUCT_PHOTO_DISCLAIMER;
            case DECOR, RECOMMEND -> legacyCaption;
        };
    }

    private final StorageService storageService;
    private final ImageDownloader imageDownloader;
    private final ObjectMapper objectMapper;

    @Value("${openrouter.api-key:}")
    private String apiKey;

    // Used for every resolution, including 1K - google/gemini-3.1-flash-image (the cheaper
    // "Nano Banana 2" model this used to default to at 1K) frequently completes with
    // finish_reason=stop and image_tokens:0 - it simply skips generating an image - with the ~9
    // reference images attached per request (room photo + up to 8 anchor/context products from
    // the Hybrid RAG product matching). Confirmed live and reproducible: two separate 1K
    // generations both failed 3/3 retries this way. Confirmed via OpenRouter's own
    // /api/v1/models/google/gemini-3.1-flash-image/endpoints and live activity log that this
    // isn't a provider-routing artifact (Vertex vs Google AI Studio): pinning the request to
    // provider.only=["google-ai-studio"] (allow_fallbacks:false, so no silent fallback to Vertex)
    // still failed, while google/gemini-3-pro-image-preview ("Nano Banana Pro") has succeeded on
    // the first try every time tested, at every resolution, with the same request shape. Costs
    // roughly 15-30x more per generation ($0.07-0.15 vs ~$0.005-0.009 for a failed flash attempt)
    // but a failed generation refunds no credits yet still burns the provider call and the user's
    // wait, so reliability wins here.
    @Value("${openrouter.model:google/gemini-3-pro-image-preview}")
    private String model;

    /** Overridable only for tests - points at a local mock server instead of the real OpenRouter API. */
    @Value("${openrouter.base-url:https://openrouter.ai/api/v1/chat/completions}")
    private String chatCompletionsUrl;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    public GenerationResult generateDesign(GenerationRequest request) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "OpenRouterAiGateway is active but openrouter.api-key (OPENROUTER_API_KEY) is not configured");
        }

        // Deliberately ignores request.model() - ImageGenerationTool always populates it from
        // spring.ai.model.image (e.g. "gemini-2.5-flash-image", no provider prefix), a bare name
        // meant for GoogleGenAiGateway's own SDK, not a valid OpenRouter model slug. Using it here
        // sent OpenRouter a malformed model id; instead of erroring, OpenRouter silently resolved
        // it to whatever it considered the closest match (google/gemini-3.1-flash-image-20260528,
        // confirmed via OpenRouter's own activity log) - functionally fine that one time, but not
        // a stable, intentional choice. The `model` field above is the only real selection.

        String promptText = request.prompt();
        if (request.hybridContext() != null && request.hybridContext().contextTextAddition() != null
                && !request.hybridContext().contextTextAddition().isBlank()) {
            promptText += "\n\nДополнительный контекст товаров: " + request.hybridContext().contextTextAddition();
        }
        boolean hasRoomPhoto = request.userImagePath() != null && !request.userImagePath().isBlank();
        if (hasRoomPhoto) {
            promptText += ROOM_PHOTO_INSTRUCTION;
        }

        List<Map<String, Object>> userContent = new ArrayList<>();
        userContent.add(Map.of("type", "text", "text", promptText));

        // Unlike Google's native SDK (inlineData Blob parts with no textual labels - Gemini
        // infers roles from part order there), OpenRouter's OpenAI-style content array needs an
        // explicit caption before each image or the model tends to treat every attached image as
        // equally-weighted style inspiration and generate an unrelated room from scratch instead
        // of editing the actual uploaded photo - confirmed by a live test that reproduced this.
        boolean roomPhotoAttached = false;
        String aspectRatio = null;
        if (hasRoomPhoto) {
            int before = userContent.size();
            userContent.add(Map.of("type", "text", "text", ROOM_PHOTO_CAPTION));
            byte[] roomPhotoBytes = addImageReference(userContent, request.userImagePath(), true);
            if (roomPhotoBytes != null) {
                roomPhotoAttached = true;
                aspectRatio = resolveAspectRatio(roomPhotoBytes);
            } else {
                userContent.subList(before, userContent.size()).clear();
            }
        }

        if (request.hybridContext() != null && request.hybridContext().anchorProducts() != null) {
            int added = 0;
            for (Product anchor : request.hybridContext().anchorProducts()) {
                if (added >= MAX_ANCHOR_IMAGES) break;
                if (anchor.getImageUrl() != null && !anchor.getImageUrl().isBlank()) {
                    int before = userContent.size();
                    userContent.add(Map.of("type", "text", "text",
                            captionFor(anchor, request.hybridContext().roles(), ANCHOR_PRODUCT_CAPTION)));
                    if (addImageReference(userContent, anchor.getImageUrl()) != null) {
                        added++;
                    } else {
                        userContent.subList(before, userContent.size()).clear();
                    }
                }
            }
        }

        if (request.hybridContext() != null && request.hybridContext().contextProducts() != null) {
            int added = 0;
            for (Product context : request.hybridContext().contextProducts()) {
                if (added >= MAX_CONTEXT_IMAGES) break;
                if (context.getImageUrl() != null && !context.getImageUrl().isBlank()) {
                    int before = userContent.size();
                    userContent.add(Map.of("type", "text", "text",
                            captionFor(context, request.hybridContext().roles(), CONTEXT_PRODUCT_CAPTION)));
                    if (addImageReference(userContent, context.getImageUrl()) != null) {
                        added++;
                    } else {
                        userContent.subList(before, userContent.size()).clear();
                    }
                }
            }
        }

        long imageParts = userContent.stream().filter(p -> "image_url".equals(p.get("type"))).count();
        log.info("OpenRouter request built: model={} (resolution={}), {} image reference(s) attached total, room photo requested={} attached={}",
                model, request.resolution(), imageParts, hasRoomPhoto, roomPhotoAttached);

        List<Map<String, Object>> messages = new ArrayList<>();
        boolean systemPromptIncluded = request.systemPrompt() != null && !request.systemPrompt().isBlank();
        if (systemPromptIncluded) {
            messages.add(Map.of("role", "system", "content", request.systemPrompt()));
        }
        messages.add(Map.of("role", "user", "content", userContent));

        // PromptConstants.IMAGE_SYSTEM_PROMPT (+ PRESET_IMAGE_CONTEXT_TEMPLATE), built by
        // PromptService.buildImageSystemPrompt and threaded through ImageGenerationTool's
        // contextSystemPrompt - logging its presence/length here confirms it actually reaches
        // the outgoing request instead of just being wired in code.
        log.info("OpenRouter system message included={}, length={}",
                systemPromptIncluded, systemPromptIncluded ? request.systemPrompt().length() : 0);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("modalities", List.of("image", "text"));
        body.put("temperature", request.temperature());
        // Generous, but confirmed live NOT to be the real fix for a missing image on its own -
        // see the retry loop below. Kept anyway as cheap insurance against genuine truncation.
        body.put("max_tokens", 16384);
        if (request.resolution() != null || aspectRatio != null) {
            Map<String, Object> imageConfig = new LinkedHashMap<>();
            if (request.resolution() != null) {
                imageConfig.put("resolution", request.resolution().getCode());
            }
            if (aspectRatio != null) {
                imageConfig.put("aspect_ratio", aspectRatio);
            }
            body.put("image_config", imageConfig);
        }

        // gemini-3.1-flash-image sometimes completes normally (finish_reason=stop, completion
        // tokens far under any budget) without including an image at all - confirmed live via
        // OpenRouter's own activity log: several real generations under identical conditions
        // (same photo, same 9 references, same resolution) came back text-only while others
        // succeeded, at a fraction of the completion tokens/cost of a real image response. Not a
        // truncation issue - the model just doesn't always comply with the image request when
        // given many reference images. Retrying the identical request is the standard mitigation
        // for this kind of probabilistic non-compliance.
        GenerationResult result = null;
        for (int attempt = 1; attempt <= MAX_IMAGE_ATTEMPTS; attempt++) {
            JsonNode message = call(body);

            byte[] imageBytes = null;
            JsonNode images = message.get("images");
            if (images != null && images.isArray() && !images.isEmpty()) {
                String dataUrl = images.get(0).path("image_url").path("url").asText(null);
                imageBytes = decodeDataUrl(dataUrl);
            }

            String description = message.path("content").asText(null);
            if (description != null) {
                description = stripJsonFence(description);
            }

            result = new GenerationResult(imageBytes, description);
            if (imageBytes != null) {
                break;
            }
            log.warn("OpenRouter returned no image on attempt {}/{}, {}",
                    attempt, MAX_IMAGE_ATTEMPTS, attempt < MAX_IMAGE_ATTEMPTS ? "retrying" : "giving up");
        }

        return result;
    }

    private JsonNode call(Map<String, Object> body) {
        String requestJson;
        try {
            requestJson = objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize OpenRouter request", e);
        }

        HttpResponse<byte[]> response;
        int attempt = 1;
        while (true) {
            try {
                HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(chatCompletionsUrl))
                        .timeout(REQUEST_TIMEOUT)
                        .header("Authorization", "Bearer " + apiKey)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                        .build();
                response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofByteArray());
            } catch (IOException e) {
                throw new RuntimeException("OpenRouter request failed", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Interrupted while calling OpenRouter", e);
            }
            // 502/503/504 from the upstream model provider ("Provider returned error: Deadline expired ...") are transient
            // overloads: a short pause and the same request usually goes through (seen live on 2026-11-04).
            int code = response.statusCode();
            if ((code == 502 || code == 503 || code == 504) && attempt < MAX_TRANSIENT_ATTEMPTS) {
                log.warn("OpenRouter returned transient status {} (attempt {}/{}), retrying", code, attempt, MAX_TRANSIENT_ATTEMPTS);
                attempt++;
                try {
                    Thread.sleep(transientRetryDelayMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Interrupted while calling OpenRouter", e);
                }
                continue;
            }
            break;
        }

        if (response.statusCode() != 200) {
            throw new RuntimeException("OpenRouter returned status " + response.statusCode() + ": "
                    + new String(response.body(), java.nio.charset.StandardCharsets.UTF_8));
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(response.body());
        } catch (IOException e) {
            throw new RuntimeException("Failed to parse OpenRouter response", e);
        }

        JsonNode choices = root.get("choices");
        if (choices == null || !choices.isArray() || choices.isEmpty()) {
            throw new RuntimeException("OpenRouter response has no choices: " + root);
        }
        JsonNode choice = choices.get(0);
        // root.get("model")/("id") is OpenRouter's own confirmation of which model actually
        // served the request (and its generation id, queryable via GET /api/v1/generation?id=...)
        // - logged separately from the requested `model` in the outgoing body so a silent
        // provider-side substitution would be visible here instead of just trusting our own request.
        log.info("OpenRouter response: id={}, model={}, finish_reason={}, native_finish_reason={}, usage={}",
                root.path("id").asText(null),
                root.path("model").asText(null),
                choice.path("finish_reason").asText(null),
                choice.path("native_finish_reason").asText(null),
                root.path("usage"));
        return choice.path("message");
    }

    /** @return the downloaded bytes if the image was added, null if the download failed (best-effort, like Google's adapter). */
    private byte[] addImageReference(List<Map<String, Object>> userContent, String pathOrUrl) {
        return addImageReference(userContent, pathOrUrl, false);
    }

    /** {@code shrink}: the user's room photo may be a multi-megabyte camera shot - see {@link #shrinkRoomPhoto}. */
    private byte[] addImageReference(List<Map<String, Object>> userContent, String pathOrUrl, boolean shrink) {
        byte[] bytes = downloadImage(pathOrUrl);
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        String mime = "image/png";
        if (shrink) {
            byte[] smaller = shrinkRoomPhoto(bytes);
            if (smaller != bytes) {
                bytes = smaller;
                mime = "image/jpeg";
            }
        }
        String dataUrl = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes);
        userContent.add(Map.of("type", "image_url", "image_url", Map.of("url", dataUrl)));
        return bytes;
    }

    /** Longest side the model gets of the room photo; the generated 1K-4K design does not need more reference detail. */
    static final int ROOM_PHOTO_MAX_SIDE = 2048;
    /** Photos above this size are re-encoded even when their pixel size is small. */
    static final int ROOM_PHOTO_MAX_BYTES = 3_000_000;

    /**
     * A room photo straight from a phone camera can be 8-12 MB; sent inline as base64 it made the image model's upstream
     * time out ("503 Deadline expired before operation could complete", seen live on 2026-11-04 for an 8.7 MB photo,
     * while a 2.7 MB one went through). Returns a JPEG of at most {@value #ROOM_PHOTO_MAX_SIDE} px on the longest side,
     * or the very same array when the photo is already small, unreadable, or re-encoding would not make it smaller.
     */
    static byte[] shrinkRoomPhoto(byte[] original) {
        try {
            java.awt.image.BufferedImage image =
                    javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(original));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                return original;
            }
            int longest = Math.max(image.getWidth(), image.getHeight());
            if (longest <= ROOM_PHOTO_MAX_SIDE && original.length <= ROOM_PHOTO_MAX_BYTES) {
                return original;
            }
            double scale = Math.min(1.0, (double) ROOM_PHOTO_MAX_SIDE / longest);
            int w = Math.max(1, (int) Math.round(image.getWidth() * scale));
            int h = Math.max(1, (int) Math.round(image.getHeight() * scale));
            java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = out.createGraphics();
            try {
                g.setColor(java.awt.Color.WHITE);
                g.fillRect(0, 0, w, h);
                g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
                g.drawImage(image, 0, 0, w, h, null);
            } finally {
                g.dispose();
            }
            javax.imageio.ImageWriter writer = javax.imageio.ImageIO.getImageWritersByFormatName("jpeg").next();
            javax.imageio.ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.88f);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            try (javax.imageio.stream.ImageOutputStream ios = javax.imageio.ImageIO.createImageOutputStream(bos)) {
                writer.setOutput(ios);
                writer.write(null, new javax.imageio.IIOImage(out, null, null), param);
            } finally {
                writer.dispose();
            }
            byte[] shrunk = bos.toByteArray();
            if (shrunk.length >= original.length) {
                return original;
            }
            log.info("Room photo shrunk for the model: {} bytes {}x{} -> {} bytes {}x{}",
                    original.length, image.getWidth(), image.getHeight(), shrunk.length, w, h);
            return shrunk;
        } catch (Exception e) {
            log.warn("Could not shrink the room photo, sending it as is: {}", e.getMessage());
            return original;
        }
    }

    private static final List<Map.Entry<String, Double>> SUPPORTED_ASPECT_RATIOS = List.of(
            Map.entry("1:1", 1.0), Map.entry("1:4", 0.25), Map.entry("1:8", 0.125),
            Map.entry("2:3", 2.0 / 3), Map.entry("3:2", 1.5), Map.entry("3:4", 0.75),
            Map.entry("4:1", 4.0), Map.entry("4:3", 4.0 / 3), Map.entry("4:5", 0.8),
            Map.entry("5:4", 1.25), Map.entry("8:1", 8.0), Map.entry("9:16", 9.0 / 16),
            Map.entry("16:9", 16.0 / 9), Map.entry("21:9", 21.0 / 9));

    /**
     * OpenRouter's own {@code /api/v1/images} usage example always pairs {@code resolution} with
     * an explicit {@code aspect_ratio} - without one, the model has to infer proportions from the
     * reference images itself, which may be part of why it sometimes skips generating an image
     * altogether at higher resolutions (see the retry loop above). Reads the room photo's actual
     * dimensions and maps to the nearest of OpenRouter's 14 supported ratios, so the generated
     * design keeps the same proportions as the uploaded photo - consistent with the mobile
     * before/after slider's own fix to stop forcing a fixed aspect ratio onto that same photo.
     */
    private String resolveAspectRatio(byte[] roomPhotoBytes) {
        try {
            java.awt.image.BufferedImage image =
                    javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(roomPhotoBytes));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                return null;
            }
            double actual = (double) image.getWidth() / image.getHeight();
            String closest = null;
            double smallestDiff = Double.MAX_VALUE;
            for (Map.Entry<String, Double> candidate : SUPPORTED_ASPECT_RATIOS) {
                double diff = Math.abs(candidate.getValue() - actual);
                if (diff < smallestDiff) {
                    smallestDiff = diff;
                    closest = candidate.getKey();
                }
            }
            return closest;
        } catch (Exception e) {
            log.warn("Failed to determine room photo dimensions for aspect_ratio: {}", e.getMessage());
            return null;
        }
    }

    private byte[] downloadImage(String url) {
        try {
            if (url == null || url.isBlank()) {
                return null;
            }
            if (url.startsWith("http://") || url.startsWith("https://")) {
                return imageDownloader.download(url).bytes();
            }
            return storageService.download(url);
        } catch (Exception e) {
            log.warn("Failed to download image from {}: {}", url, e.getMessage());
            return null;
        }
    }

    private byte[] decodeDataUrl(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            return null;
        }
        int commaIdx = dataUrl.indexOf(',');
        String base64Part = commaIdx >= 0 && dataUrl.startsWith("data:") ? dataUrl.substring(commaIdx + 1) : dataUrl;
        try {
            return Base64.getDecoder().decode(base64Part);
        } catch (IllegalArgumentException e) {
            log.warn("Failed to decode OpenRouter image data URL: {}", e.getMessage());
            return null;
        }
    }

    /** Strips a ```json ... ``` / ``` ... ``` markdown fence - OpenRouter wraps the requested JSON in one by default. */
    private String stripJsonFence(String text) {
        String trimmed = text.trim();
        if (!trimmed.startsWith("```")) {
            return trimmed;
        }
        int firstNewline = trimmed.indexOf('\n');
        if (firstNewline < 0) {
            return trimmed;
        }
        String withoutOpenFence = trimmed.substring(firstNewline + 1);
        int closeFenceIdx = withoutOpenFence.lastIndexOf("```");
        return closeFenceIdx >= 0 ? withoutOpenFence.substring(0, closeFenceIdx).trim() : withoutOpenFence.trim();
    }

    // ─────────────────── Batch (unsupported - RELAX is hidden from the UI while this gateway is active) ───────────────────

    @Override
    public BatchJobResult submitBatch(BatchRequest request) {
        throw new UnsupportedOperationException(
                "OpenRouterAiGateway does not support batch submission - OpenRouter offers no volume "
                        + "discount tier, and RELAX is hidden from the UI while this provider is active");
    }

    @Override
    public BatchJobCheckResult checkBatchJob(String jobName) {
        throw new UnsupportedOperationException(
                "OpenRouterAiGateway does not support batch polling - see submitBatch");
    }
}
