package com.designgen.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Room layout prompt block")
class RoomLayoutPromptBuilderTest {

    @Test
    @DisplayName("pins the window and the big pieces to their walls, with the keep-the-camera instructions")
    void describesLayout() {
        RoomAnalysis analysis = new RoomAnalysis("living_room",
                List.of(new RoomAnalysis.Window("left", "large")), List.of(),
                List.of(new RoomAnalysis.Item("sofa", "back", "large"),
                        new RoomAnalysis.Item("storage", "right", "large"),
                        new RoomAnalysis.Item("art", "back", "medium"),
                        new RoomAnalysis.Item("decor", "right", "small")),
                List.of(), List.of(), null);

        String block = RoomLayoutPromptBuilder.build(analysis);

        assertThat(block).startsWith("\n\nROOM LAYOUT TO PRESERVE");
        assertThat(block).contains("a large window on the LEFT wall");
        assertThat(block).contains("sofa (large) on the BACK (opposite the camera) wall");
        assertThat(block).contains("storage unit (wardrobe/cabinet) (large) on the RIGHT wall");
        assertThat(block).doesNotContain("art").doesNotContain("decor");
        assertThat(block).contains("do not mirror or rotate the room").contains("camera angle");
    }

    @Test
    @DisplayName("nothing to pin down (or no analysis) gives an empty string")
    void empty() {
        assertThat(RoomLayoutPromptBuilder.build(null)).isEmpty();
        assertThat(RoomLayoutPromptBuilder.build(
                new RoomAnalysis("other", List.of(), List.of(), List.of(), List.of(), List.of(), null))).isEmpty();
    }
}
