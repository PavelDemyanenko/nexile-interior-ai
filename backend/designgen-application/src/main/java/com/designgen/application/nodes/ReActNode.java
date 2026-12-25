package com.designgen.application.nodes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import lombok.Setter;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import com.designgen.application.ai.RateLimitExhaustedException;
import com.designgen.application.graph.DesignState;
import com.designgen.application.service.NotificationManager;
import com.designgen.application.service.PromptService;
import com.designgen.application.tools.CacheTool;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.application.tools.PresetTool;
import com.designgen.application.tools.ProductTool;
import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.domain.state.GraphStateFields;
import com.designgen.domain.state.GraphStateMap;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class ReActNode implements NodeAction<DesignState> {

    private static final com.fasterxml.jackson.databind.ObjectMapper OBJECT_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    @Qualifier("reasoningChatModel")
    private final ChatModel chatModel;

    private final PresetTool presetTool;
    private final ImageGenerationTool imageGenerationTool;
    private final ProductTool productTool;
    private final ChatMemory chatMemory;
    private final PromptService promptService;
    private final NotificationManager notificationManager;
    private final int maxIterations;
    private final String reactModel;
    private final double reactTemperature;

    private final ObjectProvider<CacheTool> cacheToolProvider;
    private final ObjectProvider<com.designgen.application.ai.ProductVisibilityChecker> productVisibilityChecker;
    private final ObjectProvider<com.designgen.application.room.RoomAnalyzer> roomAnalyzer;
    private final ObjectProvider<com.designgen.application.room.RoomLayoutVerifier> roomLayoutVerifier;
    private final boolean deterministicImagePrompt;

    public ReActNode(
            @Qualifier("reasoningChatModel") ChatModel chatModel,
            PresetTool presetTool,
            ImageGenerationTool imageGenerationTool,
            ProductTool productTool,
            ChatMemory chatMemory,
            PromptService promptService,
            NotificationManager notificationManager,
            @Value("${design.react.max-iterations:10}") int maxIterations,
            @Value("${spring.ai.model.reasoning:gemini-2.5-flash}") String reactModel,
            @Value("${spring.ai.reasoning.temperature:0.7}") double reactTemperature,
            ObjectProvider<CacheTool> cacheToolProvider,
            ObjectProvider<com.designgen.application.ai.ProductVisibilityChecker> productVisibilityChecker,
            ObjectProvider<com.designgen.application.room.RoomAnalyzer> roomAnalyzer,
            ObjectProvider<com.designgen.application.room.RoomLayoutVerifier> roomLayoutVerifier,
            @Value("${image-prompt.deterministic.enabled:true}") boolean deterministicImagePrompt) {
        this.chatModel = chatModel;
        this.presetTool = presetTool;
        this.imageGenerationTool = imageGenerationTool;
        this.productTool = productTool;
        this.chatMemory = chatMemory;
        this.promptService = promptService;
        this.notificationManager = notificationManager;
        this.maxIterations = maxIterations;
        this.reactModel = reactModel;
        this.reactTemperature = reactTemperature;
        this.cacheToolProvider = cacheToolProvider;
        this.productVisibilityChecker = productVisibilityChecker;
        this.roomAnalyzer = roomAnalyzer;
        this.roomLayoutVerifier = roomLayoutVerifier;
        this.deterministicImagePrompt = deterministicImagePrompt;
    }

    @Override
    public Map<String, Object> apply(DesignState state) {
        log.info("ReActNode: START for task: {}", state.getTaskId());

        String conversationId = "design_" + state.getTaskId();
        state.getData().put(GraphStateFields.CONVERSATION_ID, conversationId);

        // What the room looks like (windows, big furniture, free space), agreed by several vision analyses. Fail-open:
        // without it the generation runs as before, only without the measured layout in the image prompt.
        var analyzer = roomAnalyzer.getIfAvailable();
        if (analyzer != null && state.getImagePath() != null && !state.getImagePath().isBlank()) {
            analyzer.analyzeStored(state.getImagePath()).ifPresent(state::setRoomAnalysis);
        }

        Resolution contextResolution = Resolution.fromCode((String) state.getData().get("resolution"));
        GenerationMode contextMode = GenerationMode.fromCode((String) state.getData().get("mode"));
        imageGenerationTool.setContext(
                state.getTaskId(), state.getUserId(), contextResolution, contextMode,
                promptService.buildImageSystemPrompt(state),
                // FAST path: the image model never sees the agent's own prompt argument, so its text is built in code
                deterministicImagePrompt ? promptService.buildImageUserRequest(state)
                        : promptService.buildUserRequest(state),
                state.getImagePath());
        // style/mood/colorPalette/roomType are only populated on `state` after the AI's own
        // response is parsed (later in this same method) - null here for a fresh generation.
        // ProductMatchingService.buildQueryText falls back to the preset's own style/mood/
        // colorPalette in that case; customPrompt is the one genuinely early, per-session signal.
        imageGenerationTool.setPrepaid(Boolean.TRUE.equals(state.getData().get("prepaid")));
        imageGenerationTool.setPresetSlug(state.getPresetSlug(), state.getStyle(), state.getMood(),
                state.getCustomPrompt(), state.getColorPalette(), state.getRoomType(),
                state.getRoomAnalysis().orElse(null));

        try {
            chatMemory.clear(conversationId);

            chatMemory.add(conversationId, new SystemMessage(promptService.buildReActSystemPrompt(state)));

            String userRequest = promptService.buildUserRequest(state);
            chatMemory.add(conversationId, new org.springframework.ai.chat.messages.UserMessage(userRequest));

            notificationManager.notifyProgress(state.getTaskId(), "PROCESSING", 20, "Анализируем геометрию пространства...");

            List<Object> toolSources = new ArrayList<>();
            toolSources.add(presetTool);
            toolSources.add(imageGenerationTool);
            toolSources.add(productTool);
            CacheTool cacheTool = cacheToolProvider.getIfAvailable();
            if (cacheTool != null) toolSources.add(cacheTool);

            ToolCallback[] tools = ToolCallbacks.from(toolSources.toArray());
            Integer[] lastToolCallHash = { null };

            for (int iteration = 1; iteration <= maxIterations; iteration++) {
                log.info("ReAct iteration {}/{} for task: {}", iteration, maxIterations, state.getTaskId());

                List<Message> messages = chatMemory.get(conversationId);

                // Provider-neutral: derived from the reasoning ChatModel's own default options (so the options
                // class matches the provider - Google or OpenRouter/OpenAI - and model/temperature are kept);
                // only the tool callbacks are per call.
                ToolCallingChatOptions.Builder<?> optionsBuilder =
                        ((ToolCallingChatOptions) chatModel.getDefaultOptions()).mutate();
                ToolCallingChatOptions options = optionsBuilder.toolCallbacks(List.of(tools)).build();

                Prompt prompt = new Prompt(messages, options);
                ChatResponse response = chatModel.call(prompt);
                AssistantMessage assistantMessage = response.getResult().getOutput();

                chatMemory.add(conversationId, assistantMessage);

                if (!assistantMessage.hasToolCalls()) {
                    log.info("ReAct completed at iteration {}: no more tool calls", iteration);
                    log.debug("Final response: {}", assistantMessage.getText());
                    notificationManager.notifyProgress(state.getTaskId(), "PROCESSING", 80, "Формируем описание дизайна...");
                    captureGenerationArtifacts(state);
                    return buildResult(state, assistantMessage.getText());
                }

                List<ToolResponse> toolResponses = new ArrayList<>();
                for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
                    String result = safeInvokeTool(toolCall, tools, lastToolCallHash);
                    toolResponses.add(new ToolResponse(toolCall.id(), toolCall.name(), result));
                    log.info("Tool {} returned: {} chars", toolCall.name(), result.length());
                }

                ToolResponseMessage responseMessage = ToolResponseMessage.builder()
                        .responses(toolResponses)
                        .build();
                chatMemory.add(conversationId, responseMessage);
            }

            log.warn("ReAct reached max iterations ({}) for task: {}", maxIterations, state.getTaskId());
            List<Message> messages = chatMemory.get(conversationId);
            String lastContent = messages.stream()
                    .filter(m -> m instanceof AssistantMessage)
                    .map(m -> ((AssistantMessage) m).getText())
                    .reduce((first, second) -> second)
                    .orElse("Max iterations reached without final answer");
            captureGenerationArtifacts(state);
            return buildResult(state, lastContent);

        } catch (RateLimitExhaustedException e) {
            throw e;
        } catch (Exception e) {
            log.error("ReActNode failed for task: {}{}", state.getTaskId(), providerErrorDetails(e), e);
            Map<String, Object> metadata = new HashMap<>(state.getMetadata());
            metadata.put("ReActNodeStatus", "failed");
            metadata.put("ReActNodeError", e.getMessage());
            state.setError("ReAct failed: " + e.getMessage());

            GraphStateMap result = new GraphStateMap();
            result.metadata(metadata);
            result.put(GraphStateFields.STATUS, state.getStatus());
            result.put(GraphStateFields.ERROR, state.getError());
            return result;
        } finally {
            imageGenerationTool.clearContext();
        }
    }

    /**
     * Переносит артефакты, собранные ImageGenerationTool (описание сгенерированного
     * изображения и найденные по нему товары), в состояние графа.
     */
    private void captureGenerationArtifacts(DesignState state) {
        List<Map<String, Object>> contextProducts = imageGenerationTool.getContextProducts();
        String generatedPath = imageGenerationTool.getContextGeneratedImagePath();
        // Did the picture keep the room? A metric only (log + saved on the task), nothing is regenerated. It runs
        // alongside the product check below - both are independent vision calls on the finished picture.
        var layoutVerifier = roomLayoutVerifier.getIfAvailable();
        java.util.concurrent.CompletableFuture<java.util.Optional<com.designgen.application.room.RoomLayoutVerifier.Check>>
                layoutCheck = null;
        if (layoutVerifier != null && state.getRoomAnalysis().isPresent()
                && generatedPath != null && !generatedPath.isBlank()) {
            var source = state.getRoomAnalysis().get();
            layoutCheck = java.util.concurrent.CompletableFuture.supplyAsync(
                    () -> layoutVerifier.verify(source, generatedPath));
        }
        // The list is built from the reference photos sent to the image model, which may leave some out (and holds
        // suggestions that were never sent): mark what the finished picture really shows, nothing is removed
        // (fail-open, see ProductVisibilityChecker).
        var checker = productVisibilityChecker.getIfAvailable();
        if (checker != null && !contextProducts.isEmpty() && generatedPath != null && !generatedPath.isBlank()) {
            contextProducts = checker.annotate(generatedPath, contextProducts);
        }
        if (layoutCheck != null) {
            layoutCheck.join().ifPresent(check -> {
                log.info("Room layout check for task {}: {}", state.getTaskId(), check.summary());
                Map<String, Object> metadata = new HashMap<>(state.getMetadata());
                metadata.put("roomLayoutCheck", check.summary());
                state.setMetadata(metadata);
            });
        }
        List<Object> products = new ArrayList<>(contextProducts);
        if (!products.isEmpty()) {
            state.setProducts(products);
        }
        String description = imageGenerationTool.getContextDescription();
        if (description != null && !description.isBlank()) {
            state.getData().put("generationDescription", description);
        }
        if (generatedPath != null && !generatedPath.isBlank()) {
            state.setGeneratedImagePath(generatedPath);
            state.setFinalImagePath(generatedPath);
        }
        state.setCreditsSpent(imageGenerationTool.getContextCreditsSpent());
        state.setBatchQueued(imageGenerationTool.isContextBatchQueued());
    }

    private String safeInvokeTool(
            AssistantMessage.ToolCall toolCall,
            ToolCallback[] tools,
            Integer[] lastToolCallHash) {
        try {
            int hash = Objects.hash(toolCall.name(), toolCall.arguments());
            if (Objects.equals(lastToolCallHash[0], hash)) {
                return "You've already invoked this tool with the same arguments. " +
                        "Use a different approach or finish if the task is completed.";
            }
            lastToolCallHash[0] = hash;

            for (ToolCallback tool : tools) {
                if (Objects.equals(toolCall.name(), tool.getToolDefinition().name())) {
                    return tool.call(toolCall.arguments());
                }
            }
            return "Tool not found: " + toolCall.name();
        } catch (RateLimitExhaustedException e) {
            throw e;
        } catch (Exception e) {
            if (e.getCause() instanceof RateLimitExhaustedException) {
                throw (RateLimitExhaustedException) e.getCause();
            }
            log.error("Error invoking tool: {}", toolCall.name(), e);
            return "Error invoking tool: " + e.getMessage();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> buildResult(DesignState state, String finalResponse) {
        Map<String, Object> metadata = new HashMap<>(state.getMetadata());
        metadata.put("ReActNodeStatus", "completed");

        try {
            Map<String, Object> parsed = OBJECT_MAPPER.readValue(extractJsonObject(finalResponse), Map.class);

            if (parsed.containsKey("style")) state.setStyle((String) parsed.get("style"));
            if (parsed.containsKey("mood")) state.setMood((String) parsed.get("mood"));
            if (parsed.containsKey("roomType")) state.setRoomType((String) parsed.get("roomType"));
            if (parsed.containsKey("colorPalette")) {
                List<String> palette = (List<String>) parsed.get("colorPalette");
                state.setColorPalette(palette);
            }
            if (parsed.containsKey("keyElements")) {
                List<String> elements = (List<String>) parsed.get("keyElements");
                state.setKeyElements(elements);
            }
            if (parsed.containsKey("description")) {
                state.setDescription((String) parsed.get("description"));
            }
        } catch (Exception e) {
            String head = finalResponse == null ? "null"
                    : finalResponse.substring(0, Math.min(finalResponse.length(), 300));
            log.warn("Could not parse ReAct final response as JSON ({}), using raw text; length={}, starts with: {}",
                    e.getClass().getSimpleName(), finalResponse == null ? 0 : finalResponse.length(), head);
            state.setDescription(finalResponse);
        }

        state.setCurrentStep(state.getCurrentStep() + 1);

        GraphStateMap result = new GraphStateMap();
        result.metadata(metadata);
        result.put(GraphStateFields.STYLE, state.getStyle());
        result.put(GraphStateFields.MOOD, state.getMood());
        result.put(GraphStateFields.ROOM_TYPE, state.getRoomType());
        result.put(GraphStateFields.COLOR_PALETTE, state.getColorPalette());
        result.put(GraphStateFields.KEY_ELEMENTS, state.getKeyElements());
        result.put(GraphStateFields.GENERATED_IMAGE_PATH, state.getGeneratedImagePath());
        result.put(GraphStateFields.FINAL_IMAGE_PATH, state.getFinalImagePath());
        result.put(GraphStateFields.PRODUCTS, state.getProducts());
        result.put(GraphStateFields.DESCRIPTION, state.getDescription());
        result.put(GraphStateFields.CREDITS_SPENT, state.getCreditsSpent());
        result.put(GraphStateFields.BATCH_QUEUED, state.isBatchQueued());
        return result;
    }

    /**
     * The final ReAct answer is a JSON object, but without a provider-enforced schema the model may wrap it in a
     * ```json fence or add a sentence around it: returns the outermost {...} if there is one, else the text unchanged.
     */
    static String extractJsonObject(String text) {
        if (text == null) {
            return null;
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        return start >= 0 && end > start ? text.substring(start, end + 1) : text;
    }

    /**
     * The model provider's own error text (status + body) for an SDK failure such as OpenRouter's
     * "400: Provider returned error", whose message alone does not say what the provider rejected.
     */
    private static String providerErrorDetails(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof com.openai.errors.OpenAIServiceException ose) {
                String body = String.valueOf(ose.body());
                return " | provider status=" + ose.statusCode()
                        + ", body=" + (body.length() > 1500 ? body.substring(0, 1500) + "..." : body);
            }
        }
        return "";
    }
}
