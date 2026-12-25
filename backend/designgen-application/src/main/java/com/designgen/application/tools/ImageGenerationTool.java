package com.designgen.application.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.designgen.application.ai.AiGateway;
import com.designgen.application.ai.HybridPromptContext;
import com.designgen.application.ai.RateLimitExhaustedException;
import com.designgen.application.queue.BatchAggregator;
import com.designgen.application.service.PresetService;
import com.designgen.application.service.ProductMatchingService;
import com.designgen.billing.service.CreditService;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.GenerationRequest;
import com.designgen.domain.model.Product;
import com.designgen.domain.model.Resolution;
import com.designgen.infrastructure.storage.StorageService;

import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class ImageGenerationTool {

    private final AiGateway aiGateway;
    private final StorageService storageService;
    private final CreditService creditService;
    private final BatchAggregator batchAggregator;
    private final ProductMatchingService productMatchingService;
    private final PresetService presetService;
    private final com.designgen.application.service.NotificationManager notificationManager;

    private final Resolution defaultResolution;
    private final GenerationMode defaultMode;
    private final int cost1k;
    private final int cost2k;
    private final int cost4k;
    private final double premiumMultiplier;
    private final int manualSurcharge;
    private final String imageModel;
    private final float imageTemperature;

    private static final ThreadLocal<String> contextTaskId = new ThreadLocal<>();
    private static final ThreadLocal<String> contextUserId = new ThreadLocal<>();
    private static final ThreadLocal<Resolution> contextResolution = new ThreadLocal<>();
    private static final ThreadLocal<GenerationMode> contextMode = new ThreadLocal<>();
    private static final ThreadLocal<Integer> contextCreditsSpent = new ThreadLocal<>();
    /** Manual generation fulfilled by the AI pipeline: settled at submission, never checked or charged here. */
    private static final ThreadLocal<Boolean> contextPrepaid = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> contextBatchQueued = new ThreadLocal<>();
    private static final ThreadLocal<String> contextDescription = new ThreadLocal<>();
    private static final ThreadLocal<List<Map<String, Object>>> contextProducts = new ThreadLocal<>();
    private static final ThreadLocal<HybridPromptContext> contextHybrid = new ThreadLocal<>();
    private static final ThreadLocal<String> contextGeneratedImagePath = new ThreadLocal<>();
    private static final ThreadLocal<String> contextSystemPrompt = new ThreadLocal<>();
    private static final ThreadLocal<String> contextUserRequest = new ThreadLocal<>();
    private static final ThreadLocal<String> contextImagePath = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> contextPresetPremium = new ThreadLocal<>();

    public ImageGenerationTool(
            AiGateway aiGateway,
            StorageService storageService,
            CreditService creditService,
            BatchAggregator batchAggregator,
            ProductMatchingService productMatchingService,
            PresetService presetService,
            com.designgen.application.service.NotificationManager notificationManager,
            @Value("${design.image-generation.default-resolution:1K}") String defaultResolution,
            @Value("${design.image-generation.default-mode:Fast}") String defaultMode,
            @Value("${design.image-generation.cost.1k:1}") int cost1k,
            @Value("${design.image-generation.cost.2k:2}") int cost2k,
            @Value("${design.image-generation.cost.4k:3}") int cost4k,
            @Value("${design.image-generation.cost.premium-multiplier:1.5}") double premiumMultiplier,
            @Value("${design.image-generation.cost.manual-surcharge:1}") int manualSurcharge,
            @Value("${spring.ai.model.image:gemini-2.5-flash-image}") String imageModel,
            @Value("${spring.ai.image.temperature:0.9}") float imageTemperature) {
        this.aiGateway = aiGateway;
        this.storageService = storageService;
        this.creditService = creditService;
        this.batchAggregator = batchAggregator;
        this.productMatchingService = productMatchingService;
        this.presetService = presetService;
        this.notificationManager = notificationManager;
        this.defaultResolution = Resolution.fromCode(defaultResolution);
        this.defaultMode = GenerationMode.fromCode(defaultMode);
        this.cost1k = cost1k;
        this.cost2k = cost2k;
        this.cost4k = cost4k;
        this.premiumMultiplier = premiumMultiplier;
        this.manualSurcharge = manualSurcharge;
        this.imageModel = imageModel;
        this.imageTemperature = imageTemperature;
    }

    public void setContext(String taskId, String userId, Resolution resolution, GenerationMode mode,
                           String systemPrompt, String userRequest, String userImagePath) {
        contextTaskId.set(taskId);
        contextUserId.set(userId);
        contextResolution.set(resolution);
        contextMode.set(mode);
        contextCreditsSpent.set(0);
        contextPrepaid.remove();
        contextBatchQueued.remove();
        contextDescription.remove();
        contextProducts.remove();
        contextHybrid.remove();
        contextGeneratedImagePath.remove();
        contextSystemPrompt.set(systemPrompt);
        contextUserRequest.set(userRequest);
        contextImagePath.set(userImagePath);
        contextPresetPremium.remove();
    }

    public void setPrepaid(boolean prepaid) {
        contextPrepaid.set(prepaid);
    }

    private boolean isPrepaid() {
        return Boolean.TRUE.equals(contextPrepaid.get());
    }

    public void clearContext() {
        contextTaskId.remove();
        contextUserId.remove();
        contextResolution.remove();
        contextMode.remove();
        contextCreditsSpent.remove();
        contextPrepaid.remove();
        contextBatchQueued.remove();
        contextDescription.remove();
        contextProducts.remove();
        contextHybrid.remove();
        contextGeneratedImagePath.remove();
        contextSystemPrompt.remove();
        contextUserRequest.remove();
        contextImagePath.remove();
        contextPresetPremium.remove();
    }

    public int getContextCreditsSpent() {
        Integer spent = contextCreditsSpent.get();
        return spent != null ? spent : 0;
    }

    public String getContextDescription() {
        return contextDescription.get();
    }

    public List<Map<String, Object>> getContextProducts() {
        List<Map<String, Object>> products = contextProducts.get();
        return products != null ? products : List.of();
    }

    public boolean isContextBatchQueued() {
        return Boolean.TRUE.equals(contextBatchQueued.get());
    }

    public String getContextGeneratedImagePath() {
        return contextGeneratedImagePath.get();
    }

    /**
     * @param style style/mood/customPrompt/colorPalette/roomType come straight off {@code
     *     DesignState} - the Hybrid RAG semantic ranking in {@code ProductMatchingService} uses
     *     them to build a query text richer than the bare preset (see {@code
     *     ProductMatchingQuery}); the plain SQL fallback path only ever used {@code presetSlug}
     *     and ignores the rest.
     */
    public void setPresetSlug(String presetSlug, String style, String mood, String customPrompt,
                               List<String> colorPalette, String roomType) {
        setPresetSlug(presetSlug, style, mood, customPrompt, colorPalette, roomType, null);
    }

    /**
     * @param roomAnalysis what the room looks like; when present the products are picked per slot (replace/add/decor
     *     plus suggestions) instead of the plain nearest-anchor selection
     */
    public void setPresetSlug(String presetSlug, String style, String mood, String customPrompt,
                               List<String> colorPalette, String roomType,
                               com.designgen.application.room.RoomAnalysis roomAnalysis) {
        contextPresetPremium.set(isPremiumPreset(presetSlug));
        if (presetSlug != null && !presetSlug.isBlank()) {
            try {
                com.designgen.application.ai.ProductMatchingQuery matchingQuery =
                        new com.designgen.application.ai.ProductMatchingQuery(
                                presetSlug, style, mood, customPrompt, colorPalette, roomType);
                HybridPromptContext hybrid = roomAnalysis == null
                        ? productMatchingService.prepareContext(matchingQuery)
                        : productMatchingService.prepareContext(matchingQuery, roomAnalysis);
                contextHybrid.set(hybrid);
                // Deterministic "products to buy" list: exactly the anchor+context products
                // already sent to the AI as visual references (see OpenRouterAiGateway's
                // ANCHOR_PRODUCT_CAPTION/CONTEXT_PRODUCT_CAPTION) - not a post-generation guess at
                // what the AI's own free-text description meant. Replaces the old
                // findProductsForDescription item-keyword search, which could never guarantee a
                // visual match to the actual generated image and, on the default
                // GoogleGenAiGateway path, never worked at all (its JSON schema has no "items"
                // field, so that search always returned empty there).
                java.util.LinkedHashSet<Product> suggested = new java.util.LinkedHashSet<>();
                if (hybrid.anchorProducts() != null) {
                    for (Product anchor : hybrid.anchorProducts()) {
                        if (hasImage(anchor)) {
                            suggested.add(anchor);
                        }
                    }
                }
                if (hybrid.contextProducts() != null) {
                    for (Product context : hybrid.contextProducts()) {
                        // Unlike anchors, context queries don't guarantee a non-null imageUrl -
                        // filter here so the UI never renders a blank product card.
                        if (hasImage(context)) {
                            suggested.add(context);
                        }
                    }
                }
                if (hybrid.recommendedProducts() != null) {
                    // suggestions for the user only (their photos are not sent to the image model)
                    for (Product recommended : hybrid.recommendedProducts()) {
                        if (hasImage(recommended)) {
                            suggested.add(recommended);
                        }
                    }
                }
                if (!suggested.isEmpty()) {
                    List<Map<String, Object>> products = suggested.stream()
                            .map(Product::toJsonMap)
                            .collect(java.util.stream.Collectors.toList());
                    contextProducts.set(products);
                    log.info("Pre-loaded {} anchor+context products from hybrid RAG for preset '{}'",
                            products.size(), presetSlug);
                }
            } catch (Exception e) {
                log.warn("Failed to prepare hybrid context for preset '{}': {}", presetSlug, e.getMessage());
            }
        }
    }

    private boolean hasImage(Product product) {
        return product.getImageUrl() != null && !product.getImageUrl().isBlank();
    }

    private boolean isPremiumPreset(String presetSlug) {
        if (presetSlug == null || presetSlug.isBlank()) {
            return false;
        }
        return presetService.isPremium(presetSlug);
    }

    public HybridPromptContext getContextHybrid() {
        return contextHybrid.get();
    }

    @Tool(description = """
            Генерирует изображение дизайна через image model.
            Поддерживает разрешения: 1K (1024x1024), 2K (2048x2048), 4K (4096x4096).
            Режимы: Fast (Real-Time, 2-5 сек) или Relax (Batch, 10-15 мин).
            Перед генерацией проверяет наличие кредитов у пользователя.
            Возвращает путь к сохранённому изображению в storage.
            """)
    public String generateImage(
            String prompt,
            @ToolParam(required = false) Resolution resolution,
            @ToolParam(required = false) GenerationMode mode,
            @ToolParam(required = false) String userId) {

        String effectiveUserId = contextUserId.get() != null ? contextUserId.get() : userId;
        Resolution actualResolution = contextResolution.get() != null
                ? contextResolution.get()
                : (resolution != null ? resolution : defaultResolution);
        GenerationMode actualMode = contextMode.get() != null
                ? contextMode.get()
                : (mode != null ? mode : defaultMode);

        log.info("Tool: generateImage prompt length={}, resolution={}, mode={}, userId={}",
                prompt.length(), actualResolution, actualMode,
                effectiveUserId != null ? effectiveUserId.substring(0, Math.min(8, effectiveUserId.length())) : "null");
        // The ReAct reasoning agent (not this tool) composes `prompt` from the system/user
        // messages (including the user's customPrompt) - logging it in full lets us verify the
        // agent actually carried through specific instructions (e.g. "keep existing flooring")
        // instead of paraphrasing or dropping them, which can't be seen from the length alone.
        log.info("Tool: generateImage full prompt: {}", prompt);
        try {
            int cost = calculateCost(actualResolution, actualMode);

            if (!isPrepaid() && effectiveUserId != null && !effectiveUserId.isBlank()
                    && !creditService.hasEnoughCredits(effectiveUserId, cost)) {
                return "Недостаточно кредитов для генерации. Стоимость: " + cost
                        + ". Пополните баланс или используйте Relax-режим (стоит дешевле).";
            }

            if (GenerationMode.RELAX == actualMode) {
                String taskId = contextTaskId.get();
                batchAggregator.submit(taskId, effectiveUserId, prompt, actualResolution, actualMode);
                contextBatchQueued.set(true);
                return "Queued for batch processing. Image will be ready in 10-15 minutes."
                        + " Result will be delivered via WebSocket.";
            }

            String taskId = contextTaskId.get();
            notificationManager.notifyProgress(taskId, "PROCESSING", 40, "Генерируем изображение дизайна...");

            // Read all ThreadLocal context on this (calling) thread before handing off to
            // supplyAsync - its lambda body runs on a ForkJoinPool.commonPool() worker thread,
            // where these same ThreadLocals are unset, so evaluating .get() lazily inside the
            // lambda silently returned null for all of them (room photo, hybrid anchor/context
            // products, system prompt, user request) on every real (non-mock) generation. Found
            // live: the room photo was never actually sent to the model despite being uploaded.
            AiGateway.GenerationRequest generationRequest = new AiGateway.GenerationRequest(
                    contextUserRequest.get() != null ? contextUserRequest.get() : prompt,
                    imageTemperature, imageModel,
                    contextHybrid.get(),
                    contextSystemPrompt.get(),
                    contextImagePath.get(),
                    actualResolution);

            java.util.concurrent.Future<AiGateway.GenerationResult> future =
                    java.util.concurrent.CompletableFuture.supplyAsync(
                            () -> aiGateway.generateDesign(generationRequest));

            int fakeProgress = 45;
            while (!future.isDone()) {
                try {
                    Thread.sleep(5000);
                    if (!future.isDone()) {
                        fakeProgress = Math.min(fakeProgress + 5, 65);
                        notificationManager.notifyProgress(taskId, "PROCESSING", fakeProgress,
                                "Генерируем изображение дизайна...");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            AiGateway.GenerationResult generated = future.get();

            notificationManager.notifyProgress(taskId, "PROCESSING", 70, "Сохраняем изображение и подбираем товары...");

            if (generated.imageBytes() == null || generated.imageBytes().length == 0) {
                log.warn("Image generation returned no image. Model description: {}", generated.description());
                return "No image generated. Model response: "
                        + (generated.description() != null ? generated.description() : "no output");
            }

            String storagePath = buildStoragePath(effectiveUserId, ".png");
            storageService.upload(storagePath, generated.imageBytes(), "image/png");
            log.info("Image saved to: {}", storagePath);
            contextGeneratedImagePath.set(storagePath);

            if (generated.description() != null && !generated.description().isBlank()) {
                contextDescription.set(generated.description());
            }

            if (!isPrepaid() && effectiveUserId != null && !effectiveUserId.isBlank()) {
                boolean spent = creditService.spend(effectiveUserId, cost, null,
                        "Image generation " + actualResolution.getCode() + " " + actualMode.getCode());
                if (!spent) {
                    log.warn("Failed to spend credits for user {} after image generation (insufficient balance)",
                            effectiveUserId);
                    // Concurrent generations can all pass the up-front balance check; the image of one
                    // that can't be paid for must not be delivered, or it is free.
                    contextGeneratedImagePath.remove();
                    return "Недостаточно кредитов для списания за генерацию. Пополните баланс.";
                }
                contextCreditsSpent.set(getContextCreditsSpent() + cost);
            }

            return storagePath;
        } catch (RateLimitExhaustedException e) {
            throw e;
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof RateLimitExhaustedException rateLimitEx) {
                throw rateLimitEx;
            }
            log.error("generateImage failed", e);
            return "Error generating image: " + e.getMessage();
        } catch (Exception e) {
            log.error("generateImage failed", e);
            return "Error generating image: " + e.getMessage();
        }
    }

    private int calculateCost(Resolution resolution, GenerationMode mode) {
        return calculateCost(resolution, mode, Boolean.TRUE.equals(contextPresetPremium.get()));
    }

    /**
     * {@code premium} multiplies the resolution/mode price by
     * {@link #premiumMultiplier} (rounded up, so a fractional credit is never
     * undercharged) for presets flagged as premium ({@code design_preset.premium}).
     */
    private int calculateCost(Resolution resolution, GenerationMode mode, boolean premium) {
        int baseCost = switch (resolution) {
            case RES_4K -> cost4k;
            case RES_2K -> cost2k;
            default -> cost1k;
        };
        int cost = GenerationMode.FAST == mode ? baseCost * 2 : baseCost;
        if (premium) {
            cost = (int) Math.ceil(cost * premiumMultiplier);
        }
        return cost;
    }

    /**
     * The RELAX-equivalent price (base cost, no FAST 2x multiplier) for a given resolution/preset
     * - used by {@code ManualGenerationService}'s paid operator-fulfilled generation, which is
     * positioned as RELAX's replacement (slow/cheap, just fulfilled by a human instead of Google's
     * Batch API) and should cost exactly what RELAX would have, not a new made-up price.
     */
    public int calculateManualGenerationCost(Resolution resolution, boolean premium) {
        int cost = calculateCost(resolution, GenerationMode.RELAX, false) + manualSurcharge;
        if (premium) {
            cost = (int) Math.ceil(cost * premiumMultiplier);
        }
        return cost;
    }

    /**
     * The raw cost constants {@link #calculateCost} is built from, for clients that want to show
     * a pre-generation price estimate without duplicating the formula's numbers by hand (they
     * still need to replicate the formula itself - FAST=2x/RELAX=1x, premium=ceil(cost*multiplier)
     * - since this is display-only; the backend remains the sole source of truth for what's
     * actually charged, computed fresh in {@link #calculateCost} at generation time).
     */
    public PricingConfig getPricingConfig() {
        return new PricingConfig(cost1k, cost2k, cost4k, premiumMultiplier, manualSurcharge);
    }

    public record PricingConfig(int cost1k, int cost2k, int cost4k, double premiumMultiplier, int manualSurcharge) {}

    public String generateImage(GenerationRequest request) {
        return generateImage(
                request.getPrompt(),
                request.getResolution(),
                 request.getMode(),
                 request.getUserId());
    }

    private String buildStoragePath(String userId, String extension) {
        String userDir = (userId != null && !userId.isBlank()) ? userId : "anonymous";
        return String.format("generated/%s/%s/%s%s",
                userDir, java.time.LocalDate.now(), java.util.UUID.randomUUID(), extension);
    }

    public BatchJobCheckResult checkBatchJob(String jobName) {
        AiGateway.BatchJobCheckResult gatewayResult = aiGateway.checkBatchJob(jobName);

        if (gatewayResult.status() != AiGateway.BatchStatus.SUCCEEDED) {
            return new BatchJobCheckResult(
                    BatchJobStatus.valueOf(gatewayResult.status().name()),
                    null, gatewayResult.error());
        }

        List<BatchImageResult> results = new ArrayList<>();
        for (AiGateway.BatchImageResult item : gatewayResult.results()) {
            String taskId = item.id();
            Map<String, String> meta = item.metadata() != null ? item.metadata() : Map.of();
            String userId = meta.getOrDefault("userId", "");
            String resolutionCode = meta.getOrDefault("resolution", "1K");
            String modeCode = meta.getOrDefault("mode", "RELAX");

            if (item.error() != null) {
                results.add(new BatchImageResult(taskId, userId, resolutionCode, modeCode, null, item.error()));
                continue;
            }

            if (item.imageBytes() == null) {
                results.add(new BatchImageResult(taskId, userId, resolutionCode, modeCode, null, "No image data"));
                continue;
            }

            String storagePath = buildStoragePath(userId, ".png");
            storageService.upload(storagePath, item.imageBytes(), "image/png");
            log.info("Batch image saved: taskId={}, path={}", taskId, storagePath);
            results.add(new BatchImageResult(taskId, userId, resolutionCode, modeCode, storagePath, null));
        }

        return new BatchJobCheckResult(BatchJobStatus.SUCCEEDED, results, null);
    }

    public boolean spendCreditsForBatch(String userId, Resolution resolution, GenerationMode mode, String presetSlug) {
        if (userId == null || userId.isBlank()) return true;
        int cost = calculateBatchCost(resolution, mode, presetSlug);
        boolean spent = creditService.spend(userId, cost, null,
                "Image batch generation " + resolution.getCode() + " " + mode.getCode());
        if (!spent) {
            log.warn("Failed to spend credits for batch task of user {} (insufficient balance)", userId);
        }
        return spent;
    }

    public int calculateBatchCost(Resolution resolution, GenerationMode mode, String presetSlug) {
        return calculateCost(resolution, mode, isPremiumPreset(presetSlug));
    }

    /**
     * Pure cost calculation (no side effects), safe to call from other services
     * before generation starts - e.g. an upfront credit-sufficiency check so a
     * task never gets dispatched only to fail deep inside the async pipeline
     * with no image ever produced.
     */
    public int calculateExpectedCost(Resolution resolution, GenerationMode mode, String presetSlug) {
        return calculateCost(resolution, mode, isPremiumPreset(presetSlug));
    }

    public record BatchJobCheckResult(BatchJobStatus status, List<BatchImageResult> results, String error) {}

    public record BatchImageResult(String taskId, String userId, String resolution,
                                   String mode, String imagePath, String error) {}

    public enum BatchJobStatus { SUCCEEDED, RUNNING, FAILED }
}
