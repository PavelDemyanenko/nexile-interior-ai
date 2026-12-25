package com.designgen.application.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.designgen.infrastructure.storage.ImageDownloader;
import com.designgen.infrastructure.storage.StorageService;

import com.google.genai.Client;
import com.google.genai.Models;
import com.google.genai.types.BatchJob;
import com.google.genai.types.BatchJobDestination;
import com.google.genai.types.BatchJobSource;
import com.google.genai.types.Blob;
import com.google.genai.types.Candidate;
import com.google.genai.types.Content;
import com.google.genai.types.CreateBatchJobConfig;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.GetBatchJobConfig;
import com.google.genai.types.ImageConfig;
import com.google.genai.types.InlinedRequest;
import com.google.genai.types.InlinedResponse;
import com.google.genai.types.JobError;
import com.google.genai.types.JobState;
import com.google.genai.types.Part;
import com.google.genai.types.Schema;
import com.google.genai.types.Type;
import com.google.genai.types.WebhookConfig;

import lombok.extern.slf4j.Slf4j;

/**
 * Adapter that implements {@link AiGateway} using the Google GenAI SDK.
 * Active only when {@code llm.provider=google-genai}.
 *
 * <p>All vendor-specific concerns — {@code responseSchema},
 * {@code responseModalities("TEXT","IMAGE")}, batch job creation/polling —
 * are encapsulated here so that business logic stays provider-agnostic.
 */
@Slf4j
@Component("rawAiGateway")
@ConditionalOnProperty(name = "llm.provider", havingValue = "google-genai")
public class GoogleGenAiGateway implements AiGateway {

    private final Client googleGenAiClient;
    private final Models googleGenAiModels;
    private final StorageService storageService;
    private final ImageDownloader imageDownloader;

    @Value("${spring.ai.model.image:gemini-2.5-flash-image}")
    private String imageModel;

    @Value("${spring.ai.image.temperature:0.9}")
    private float imageTemperature;

    public GoogleGenAiGateway(
            ObjectProvider<Client> googleGenAiClient,
            ObjectProvider<Models> googleGenAiModels,
            StorageService storageService,
            ImageDownloader imageDownloader) {
        this.googleGenAiClient = googleGenAiClient.getIfAvailable();
        this.googleGenAiModels = googleGenAiModels.getIfAvailable();
        this.storageService = storageService;
        this.imageDownloader = imageDownloader;
    }

    // ─────────────────────── Fast generation ───────────────────────

    @Override
    public GenerationResult generateDesign(GenerationRequest request) {
        if (googleGenAiModels == null) {
            throw new IllegalStateException(
                    "GoogleGenAiGateway is active but Models bean is not available");
        }

        String model = (request.model() != null && !request.model().isBlank())
                ? request.model() : imageModel;
        String generationPrompt = request.prompt();

        if (request.hybridContext() != null && request.hybridContext().contextTextAddition() != null
                && !request.hybridContext().contextTextAddition().isBlank()) {
            generationPrompt += "\n\nДополнительный контекст товаров: "
                    + request.hybridContext().contextTextAddition();
        }

        Schema responseSchema = Schema.builder()
                .type(Type.Known.OBJECT)
                .properties(Map.of(
                        "description", Schema.builder().type(Type.Known.STRING).build(),
                        "style", Schema.builder().type(Type.Known.STRING).build(),
                        "mood", Schema.builder().type(Type.Known.STRING).build(),
                        "roomType", Schema.builder().type(Type.Known.STRING).build(),
                        "colorPalette", Schema.builder()
                                .type(Type.Known.ARRAY)
                                .items(Schema.builder().type(Type.Known.STRING).build())
                                .build(),
                        "keyElements", Schema.builder()
                                .type(Type.Known.ARRAY)
                                .items(Schema.builder().type(Type.Known.STRING).build())
                                .build(),
                        "generatedImagePath", Schema.builder().type(Type.Known.STRING).build(),
                        "products", Schema.builder()
                                .type(Type.Known.ARRAY)
                                .items(Schema.builder()
                                        .type(Type.Known.OBJECT)
                                        .properties(Map.of(
                                                "name", Schema.builder().type(Type.Known.STRING).build(),
                                                "category", Schema.builder().type(Type.Known.STRING).build(),
                                                "price", Schema.builder().type(Type.Known.NUMBER).build(),
                                                "purchaseUrl", Schema.builder().type(Type.Known.STRING).build()
                                        ))
                                        .build())
                                .build()
                ))
                .required(List.of("description", "style", "generatedImagePath"))
                .build();

        GenerateContentConfig.Builder configBuilder = GenerateContentConfig.builder()
                .temperature(request.temperature())
                .responseModalities("TEXT", "IMAGE")
                .responseMimeType("application/json")
                .responseSchema(responseSchema);

        if (request.resolution() != null) {
            configBuilder.imageConfig(ImageConfig.builder()
                    .imageSize(request.resolution().getCode())
                    .build());
        }

        if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
            Content systemInstruction = Content.builder()
                    .role("system")
                    .parts(Part.builder().text(request.systemPrompt()).build())
                    .build();
            configBuilder.systemInstruction(systemInstruction);
        }

        GenerateContentConfig config = configBuilder.build();

        List<Part> parts = new ArrayList<>();
        parts.add(Part.builder().text(generationPrompt).build());

        if (request.userImagePath() != null && !request.userImagePath().isBlank()) {
            try {
                byte[] roomBytes = downloadImage(request.userImagePath());
                if (roomBytes != null && roomBytes.length > 0) {
                    Blob blob = Blob.builder()
                            .mimeType("image/png")
                            .data(roomBytes)
                            .build();
                    parts.add(Part.builder().inlineData(blob).build());
                    log.info("User room image loaded from S3: {} ({} bytes)",
                            request.userImagePath(), roomBytes.length);
                }
            } catch (Exception e) {
                log.warn("Failed to download user room image {}: {}",
                        request.userImagePath(), e.getMessage());
            }
        }

        if (request.hybridContext() != null
                && request.hybridContext().anchorProducts() != null) {
            for (var anchor : request.hybridContext().anchorProducts()) {
                if (anchor.getImageUrl() != null && !anchor.getImageUrl().isBlank()) {
                    try {
                        byte[] imageBytes = downloadImage(anchor.getImageUrl());
                        if (imageBytes != null && imageBytes.length > 0) {
                            Blob blob = Blob.builder()
                                    .mimeType("image/png")
                                    .data(imageBytes)
                                    .build();
                            parts.add(Part.builder().inlineData(blob).build());
                        }
                    } catch (Exception e) {
                        log.warn("Failed to download anchor product image {}: {}",
                                anchor.getImageUrl(), e.getMessage());
                    }
                }
            }
        }

        Content content = Content.builder()
                .role("user")
                .parts(parts)
                .build();

        GenerateContentResponse response =
                googleGenAiModels.generateContent(model, content, config);

        String description = null;
        byte[] imageBytes = null;

        for (Part part : response.parts()) {
            if (part.text().isPresent()) {
                description = part.text().get();
            }
            if (part.inlineData().isPresent()) {
                imageBytes = part.inlineData().get().data().orElse(null);
            }
        }

        return new GenerationResult(imageBytes, description);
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

    // ─────────────────────── Batch submission ───────────────────────

    @Override
    public BatchJobResult submitBatch(BatchRequest request) {
        if (googleGenAiClient == null) {
            throw new IllegalStateException(
                    "GoogleGenAiGateway is active but Client bean is not available");
        }

        List<InlinedRequest> inlinedRequests = new ArrayList<>();
        for (BatchItem item : request.items()) {
            Content content = Content.builder()
                    .role("user")
                    .parts(Part.builder().text(item.prompt()).build())
                    .build();

            GenerateContentConfig.Builder itemConfigBuilder = GenerateContentConfig.builder()
                    .temperature(request.temperature())
                    .responseModalities("IMAGE", "TEXT");
            if (item.resolution() != null) {
                itemConfigBuilder.imageConfig(ImageConfig.builder()
                        .imageSize(item.resolution().getCode())
                        .build());
            }
            GenerateContentConfig genConfig = itemConfigBuilder.build();

            InlinedRequest req = InlinedRequest.builder()
                    .model(request.model() != null ? request.model() : imageModel)
                    .contents(content)
                    .config(genConfig)
                    .metadata(item.metadata() != null ? item.metadata() : Map.of())
                    .build();
            inlinedRequests.add(req);
        }

        BatchJobSource source = BatchJobSource.builder()
                .inlinedRequests(inlinedRequests)
                .build();

        CreateBatchJobConfig.Builder configBuilder = CreateBatchJobConfig.builder()
                .displayName(request.displayName() != null
                        ? request.displayName()
                        : "designgen-batch-" + UUID.randomUUID());

        if (request.webhookUrl() != null && !request.webhookUrl().isBlank()) {
            String urlWithSecret = request.webhookUrl();
            if (request.webhookSecret() != null && !request.webhookSecret().isBlank()) {
                String base = request.webhookUrl();
                if (base.endsWith("/")) {
                    base = base.substring(0, base.length() - 1);
                }
                int queryIdx = base.indexOf('?');
                if (queryIdx >= 0) {
                    base = base.substring(0, queryIdx);
                }
                urlWithSecret = base + "/" + request.webhookSecret();
            }
            WebhookConfig webhookConfig = WebhookConfig.builder()
                    .uris(urlWithSecret)
                    .build();
            configBuilder.webhookConfig(webhookConfig);
            log.info("Webhook configured: {}", request.webhookUrl());
        }

        CreateBatchJobConfig config = configBuilder.build();

        BatchJob job = googleGenAiClient.batches.create(
                request.model() != null ? request.model() : imageModel,
                source, config);
        String jobName = job.name()
                .orElseThrow(() -> new RuntimeException("Batch job created without a name"));
        log.info("Batch job created: {}, requests: {}, state: {}", jobName,
                request.items().size(), job.state().map(JobState::toString).orElse("UNKNOWN"));

        return new BatchJobResult(jobName);
    }

    // ─────────────────────── Batch polling ───────────────────────

    @Override
    public BatchJobCheckResult checkBatchJob(String jobName) {
        if (googleGenAiClient == null) {
            return new BatchJobCheckResult(BatchStatus.RUNNING, null,
                    "GenAI client not configured");
        }

        GetBatchJobConfig getConfig = GetBatchJobConfig.builder().build();
        BatchJob job = googleGenAiClient.batches.get(jobName, getConfig);
        JobState.Known state = job.state()
                .map(JobState::knownEnum)
                .orElse(JobState.Known.JOB_STATE_UNSPECIFIED);
        log.info("Batch job {} state: {}", jobName, state);

        return switch (state) {
            case JOB_STATE_SUCCEEDED -> {
                List<BatchImageResult> results = extractImagesFromBatchJob(job);
                yield new BatchJobCheckResult(BatchStatus.SUCCEEDED, results, null);
            }
            case JOB_STATE_FAILED, JOB_STATE_CANCELLED, JOB_STATE_EXPIRED -> {
                String error = job.error()
                        .flatMap(JobError::message)
                        .orElse("Batch job ended with state: " + state);
                yield new BatchJobCheckResult(BatchStatus.FAILED, null, error);
            }
            default -> new BatchJobCheckResult(BatchStatus.RUNNING, null, null);
        };
    }

    private List<BatchImageResult> extractImagesFromBatchJob(BatchJob job) {
        List<InlinedResponse> responses = job.dest()
                .flatMap(BatchJobDestination::inlinedResponses)
                .orElseThrow(() -> new RuntimeException("Batch job has no inlined responses"));

        List<BatchImageResult> results = new ArrayList<>();

        for (InlinedResponse resp : responses) {
            Map<String, String> meta = resp.metadata().orElse(Map.of());
            String taskId = meta.getOrDefault("taskId", "");

            if (resp.error().isPresent()) {
                String errorMsg = resp.error().flatMap(JobError::message).orElse("Unknown error");
                results.add(new BatchImageResult(taskId, meta, null, errorMsg));
                continue;
            }

            try {
                GenerateContentResponse genResponse = resp.response()
                        .orElseThrow(() -> new RuntimeException("No GenerateContentResponse"));

                List<Candidate> candidates = genResponse.candidates()
                        .orElseThrow(() -> new RuntimeException("No candidates"));

                if (candidates.isEmpty()) {
                    results.add(new BatchImageResult(taskId, meta, null, "No candidates"));
                    continue;
                }

                Content content = candidates.getFirst().content()
                        .orElseThrow(() -> new RuntimeException("No content"));

                List<Part> parts = content.parts()
                        .orElseThrow(() -> new RuntimeException("No parts"));

                byte[] imageBytes = null;
                for (Part part : parts) {
                    if (part.inlineData().isPresent()) {
                        Blob blob = part.inlineData().get();
                        imageBytes = blob.data().orElse(null);
                        break;
                    }
                }

                if (imageBytes == null) {
                    results.add(new BatchImageResult(taskId, meta, null, "No image data"));
                    continue;
                }

                results.add(new BatchImageResult(taskId, meta, imageBytes, null));

            } catch (Exception e) {
                log.error("Error extracting image for taskId: {}", taskId, e);
                results.add(new BatchImageResult(taskId, meta, null, e.getMessage()));
            }
        }

        return results;
    }
}
