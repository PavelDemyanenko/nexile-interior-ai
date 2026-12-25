package com.designgen.application.nodes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.application.graph.DesignState;
import com.designgen.domain.model.TaskStatus;
import com.designgen.shared.exception.ErrorCodes;

@DisplayName("FormatResponseNode unit tests")
class FormatResponseNodeTest {

    private final FormatResponseNode node = new FormatResponseNode();

    @Test
    @DisplayName("marks the task COMPLETED when a final image path is present")
    void completesWhenImagePathPresent() {
        DesignState state = DesignState.initial("task-1", "user-1", "uploads/room.jpg");
        state.setFinalImagePath("generated/user-1/2026-09-17/abc.png");
        state.setStyle("Loft");

        Map<String, Object> result = node.apply(state);

        assertThat(state.getStatus()).isEqualTo(TaskStatus.COMPLETED);
        assertThat(state.getError()).isNull();
        assertThat(state.getErrorCode()).isNull();
        assertThat(result.get("status")).isEqualTo(TaskStatus.COMPLETED);
        assertThat(result.get("finalImagePath")).isEqualTo("generated/user-1/2026-09-17/abc.png");
    }

    @Test
    @DisplayName("marks the task FAILED instead of silently COMPLETED when no image was generated")
    void failsWhenImagePathMissing() {
        DesignState state = DesignState.initial("task-2", "user-1", "uploads/room.jpg");
        // Simulates every generateImage attempt failing (e.g. OpenRouter returning no image
        // 3/3 retries) - ImageGenerationTool never sets a final image path in that case, but the
        // ReAct agent can still finish with a valid-looking JSON summary.

        Map<String, Object> result = node.apply(state);

        assertThat(state.getStatus()).isEqualTo(TaskStatus.FAILED);
        assertThat(state.getError()).isNotBlank();
        assertThat(state.getErrorCode()).isEqualTo(ErrorCodes.GENERATION_FAILED);
        assertThat(result.get("status")).isEqualTo(TaskStatus.FAILED);
        assertThat(result.get("errorCode")).isEqualTo(ErrorCodes.GENERATION_FAILED);
        assertThat(result.get("finalImagePath")).isNull();
    }

    @Test
    @DisplayName("marks the task FAILED when the final image path is blank, not just null")
    void failsWhenImagePathBlank() {
        DesignState state = DesignState.initial("task-3", "user-1", "uploads/room.jpg");
        state.setFinalImagePath("   ");

        node.apply(state);

        assertThat(state.getStatus()).isEqualTo(TaskStatus.FAILED);
        assertThat(state.getErrorCode()).isEqualTo(ErrorCodes.GENERATION_FAILED);
    }
}
