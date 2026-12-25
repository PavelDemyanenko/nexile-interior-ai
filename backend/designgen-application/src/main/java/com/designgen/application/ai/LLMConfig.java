package com.designgen.application.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.designgen.application.service.PresetService;
import com.designgen.domain.model.DesignPreset;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

@Slf4j
@Configuration
public class LLMConfig {

    @Bean
    @ConditionalOnProperty(name = "llm.provider", havingValue = "mock", matchIfMissing = true)
    public ChatModel mockChatModel(PresetService presetService, ObjectMapper objectMapper) {
        return new MockChatModel(presetService, objectMapper);
    }

    @Bean
    @Qualifier("reasoningChatModel")
    @ConditionalOnProperty(name = "llm.provider", havingValue = "mock", matchIfMissing = true)
    public ChatModel mockReasoningChatModel(PresetService presetService, ObjectMapper objectMapper) {
        return new MockChatModel(presetService, objectMapper);
    }

    @Bean
    @Qualifier("imageChatModel")
    @ConditionalOnProperty(name = "llm.provider", havingValue = "mock", matchIfMissing = true)
    public ChatModel mockImageChatModel(PresetService presetService, ObjectMapper objectMapper) {
        return new MockChatModel(presetService, objectMapper);
    }

    /**
     * Scripted mock reasoning model: on the first turn calls {@code generateImage},
     * then finishes with a JSON description once the tool result is back in the
     * conversation. The final description reflects the *actually selected* preset
     * (read back from the "Пресет дизайна: {slug}" line {@link com.designgen.application.service.PromptService}
     * embeds in the user prompt) instead of always describing a Scandinavian living
     * room, so switching presets is visible even without a real LLM.
     */
    static class MockChatModel implements ChatModel {

        private static final String PRESET_LINE_PREFIX = "Пресет дизайна: ";

        private static final List<String> DEFAULT_COLOR_PALETTE = List.of(
                "#FFFFFF — Белый", "#F5F2EC — Бежевый", "#8B7355 — Тёплый древесный", "#C4C7C8 — Светло-серый");
        private static final List<String> DEFAULT_KEY_ELEMENTS = List.of(
                "Деревянный паркет", "Белые стены", "Льняные шторы", "Кашпо с растением");

        private final PresetService presetService;
        private final ObjectMapper objectMapper;

        MockChatModel(PresetService presetService, ObjectMapper objectMapper) {
            this.presetService = presetService;
            this.objectMapper = objectMapper;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            List<Message> messages = prompt.getInstructions();
            boolean hasToolResponse = messages.stream()
                    .anyMatch(m -> m instanceof ToolResponseMessage);

            if (hasToolResponse) {
                AssistantMessage message = new AssistantMessage(buildFinalResponse(messages));
                return new ChatResponse(List.of(new Generation(message)));
            }

            AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                    "call_mock_1",
                    "function",
                    "generateImage",
                    """
                    {"prompt":"Generate an interior design based on the selected preset"}""");
            AssistantMessage message = AssistantMessage.builder()
                    .content("")
                    .toolCalls(List.of(toolCall))
                    .build();
            return new ChatResponse(List.of(new Generation(message)));
        }

        private String buildFinalResponse(List<Message> messages) {
            DesignPreset preset = extractPresetSlug(messages)
                    .flatMap(presetService::getBySlug)
                    .orElse(null);

            Map<String, Object> response = new LinkedHashMap<>();
            String style = preset != null && preset.getStyle() != null ? preset.getStyle() : "Скандинавский";
            String mood = preset != null && preset.getMood() != null ? preset.getMood() : "Уютный и светлый";
            String roomType = preset != null && preset.getRoomType() != null ? preset.getRoomType() : "Гостиная";
            List<String> colorPalette = preset != null && !preset.getColorPalette().isEmpty()
                    ? preset.getColorPalette() : DEFAULT_COLOR_PALETTE;
            List<String> keyElements = preset != null && !preset.getKeyElements().isEmpty()
                    ? preset.getKeyElements() : DEFAULT_KEY_ELEMENTS;

            response.put("description", String.format(
                    "Дизайн интерьера в стиле %s. %s, %s.",
                    style, roomType, String.join(", ", keyElements)));
            response.put("style", style);
            response.put("mood", mood);
            response.put("roomType", roomType);
            response.put("colorPalette", colorPalette);
            response.put("keyElements", keyElements);

            try {
                return objectMapper.writeValueAsString(response);
            } catch (Exception e) {
                log.warn("Failed to serialize mock LLM response, falling back to plain text", e);
                return "{\"description\":\"Дизайн интерьера в стиле " + style + "\",\"style\":\"" + style + "\"}";
            }
        }

        private java.util.Optional<String> extractPresetSlug(List<Message> messages) {
            return messages.stream()
                    .filter(m -> m instanceof UserMessage)
                    .map(m -> ((UserMessage) m).getText())
                    .filter(text -> text != null)
                    .flatMap(text -> text.lines())
                    .filter(line -> line.startsWith(PRESET_LINE_PREFIX))
                    .map(line -> line.substring(PRESET_LINE_PREFIX.length()).trim())
                    .filter(slug -> !slug.isEmpty())
                    .findFirst();
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.empty();
        }

        @Override
        public org.springframework.ai.chat.prompt.ChatOptions getDefaultOptions() {
            return null;
        }
    }
}
