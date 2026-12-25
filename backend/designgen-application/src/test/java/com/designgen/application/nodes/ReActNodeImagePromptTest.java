package com.designgen.application.nodes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;

import com.designgen.application.ai.ProductVisibilityChecker;
import com.designgen.application.graph.DesignState;
import com.designgen.application.service.NotificationManager;
import com.designgen.application.room.RoomAnalysis;
import com.designgen.application.room.RoomAnalyzer;
import com.designgen.application.service.PromptService;
import com.designgen.application.tools.CacheTool;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.application.tools.PresetTool;
import com.designgen.application.tools.ProductTool;

/**
 * On the FAST path the image model never sees the ReAct agent's own prompt argument, so ReActNode hands the image tool
 * a text that is built in code (preset + preservation phrases + measured room layout).
 */
@DisplayName("ReActNode - text and room analysis given to the image tool")
class ReActNodeImagePromptTest {

    private static final String PATH = "uploads/u1/room.jpg";
    private static final RoomAnalysis ANALYSIS = new RoomAnalysis("living_room",
            List.of(new RoomAnalysis.Window("left", "large")), List.of(), List.of(), List.of(), List.of(), null);

    private final ImageGenerationTool tool = mock(ImageGenerationTool.class);
    private final PromptService prompts = mock(PromptService.class);
    private final RoomAnalyzer analyzer = mock(RoomAnalyzer.class);

    @SuppressWarnings("unchecked")
    private ReActNode node(boolean deterministic, boolean withAnalyzer) {
        ObjectProvider<CacheTool> cache = mock(ObjectProvider.class);
        ObjectProvider<ProductVisibilityChecker> checker = mock(ObjectProvider.class);
        ObjectProvider<RoomAnalyzer> analyzers = mock(ObjectProvider.class);
        ObjectProvider<com.designgen.application.room.RoomLayoutVerifier> verifiers = mock(ObjectProvider.class);
        when(analyzers.getIfAvailable()).thenReturn(withAnalyzer ? analyzer : null);
        return new ReActNode(mock(ChatModel.class), mock(PresetTool.class), tool, mock(ProductTool.class),
                mock(ChatMemory.class), prompts, mock(NotificationManager.class), 3, "m", 0.7, cache, checker,
                analyzers, verifiers, deterministic);
    }

    private DesignState state() {
        DesignState state = DesignState.initial("t1", "u1", PATH);
        state.setPresetSlug("scandinavian-minimal");
        return state;
    }

    @Test
    @DisplayName("the image tool gets the in-code text, built AFTER the room analysis is stored in the state")
    void deterministicTextWithAnalysis() {
        when(analyzer.analyzeStored(PATH)).thenReturn(Optional.of(ANALYSIS));
        when(prompts.buildImageSystemPrompt(any())).thenReturn("SYSTEM");
        when(prompts.buildImageUserRequest(any())).thenAnswer(i ->
                ((DesignState) i.getArgument(0)).getRoomAnalysis().isPresent() ? "TEXT+LAYOUT" : "TEXT");

        node(true, true).apply(state());

        verify(tool).setContext(eq("t1"), eq("u1"), any(), any(), eq("SYSTEM"), eq("TEXT+LAYOUT"), eq(PATH));
        verify(prompts, never()).buildUserRequest(any());
    }

    @Test
    @DisplayName("no analyzer bean or a failed analysis: generation goes on with the text without the layout")
    void failOpen() {
        when(prompts.buildImageUserRequest(any())).thenAnswer(i ->
                ((DesignState) i.getArgument(0)).getRoomAnalysis().isPresent() ? "TEXT+LAYOUT" : "TEXT");
        node(true, false).apply(state());
        verify(tool).setContext(eq("t1"), eq("u1"), any(), any(), any(), eq("TEXT"), eq(PATH));

        when(analyzer.analyzeStored(PATH)).thenReturn(Optional.empty());
        node(true, true).apply(state());
        verify(tool, org.mockito.Mockito.times(2))
                .setContext(eq("t1"), eq("u1"), any(), any(), any(), eq("TEXT"), eq(PATH));
    }

    @Test
    @DisplayName("flag off: the previous static request text is used and no analysis is made")
    void legacyWhenFlagOff() {
        when(prompts.buildUserRequest(any())).thenReturn("LEGACY");

        node(false, true).apply(state());

        verify(tool).setContext(eq("t1"), eq("u1"), any(), any(), any(), eq("LEGACY"), eq(PATH));
        verify(prompts, never()).buildImageUserRequest(any());
    }
}
