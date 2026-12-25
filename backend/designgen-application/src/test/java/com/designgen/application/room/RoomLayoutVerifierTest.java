package com.designgen.application.room;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.application.room.RoomAnalysis.Item;
import com.designgen.application.room.RoomAnalysis.Window;
import com.designgen.infrastructure.storage.StorageService;

@DisplayName("Room layout check of a generated picture")
class RoomLayoutVerifierTest {

    private static RoomAnalysis room(String windowWall, Item... items) {
        return new RoomAnalysis("living_room", List.of(new Window(windowWall, "large")), List.of(), List.of(items),
                List.of(), List.of(), null);
    }

    private static final Item SOFA_BACK = new Item("sofa", "back", "large");
    private static final Item STORAGE_RIGHT = new Item("storage", "right", "large");

    @Test
    @DisplayName("window, sofa and the big storage unit on the same walls: PASS (new decor and furniture do not matter)")
    void pass() {
        RoomLayoutVerifier.Check check = RoomLayoutVerifier.compare(room("left", SOFA_BACK, STORAGE_RIGHT),
                room("left", SOFA_BACK, STORAGE_RIGHT, new Item("armchair", "left", "medium"),
                        new Item("lighting", "left", "large")));

        assertThat(check.pass()).isTrue();
        assertThat(check.summary()).isEqualTo("PASS");
    }

    @Test
    @DisplayName("the window on another wall is a FAIL and says where it went")
    void windowMoved() {
        RoomLayoutVerifier.Check check = RoomLayoutVerifier.compare(room("left", SOFA_BACK), room("back", SOFA_BACK));

        assertThat(check.pass()).isFalse();
        assertThat(check.problems()).anyMatch(p -> p.startsWith("window moved from [left] to [back]"));
        assertThat(check.summary()).startsWith("FAIL: window moved");
    }

    @Test
    @DisplayName("the sofa moved to another wall or vanished is a FAIL")
    void sofaMoved() {
        assertThat(RoomLayoutVerifier.compare(room("left", SOFA_BACK), room("left", new Item("sofa", "right", "large")))
                .problems()).anyMatch(p -> p.startsWith("sofa moved"));
        assertThat(RoomLayoutVerifier.compare(room("left", SOFA_BACK), room("left")).pass()).isFalse();
    }

    @Test
    @DisplayName("a large storage unit that is gone from its wall is caught; a smaller one still on that wall is enough")
    void bigPieceGone() {
        assertThat(RoomLayoutVerifier.compare(room("left", SOFA_BACK, STORAGE_RIGHT), room("left", SOFA_BACK))
                .problems()).contains("large storage on the right wall is gone");
        assertThat(RoomLayoutVerifier.compare(room("left", SOFA_BACK, STORAGE_RIGHT),
                room("left", SOFA_BACK, new Item("storage", "right", "medium"))).pass()).isTrue();
    }

    @Test
    @DisplayName("nothing to compare (empty source room) always passes")
    void emptySource() {
        assertThat(RoomLayoutVerifier.compare(
                new RoomAnalysis("other", List.of(), List.of(), List.of(), List.of(), List.of(), null),
                room("back", SOFA_BACK)).pass()).isTrue();
    }

    @Test
    @DisplayName("verify() analyses the stored picture; a failed analysis or download is fail-open (empty)")
    void verifyFailOpen() {
        RoomAnalyzer analyzer = mock(RoomAnalyzer.class);
        StorageService storage = mock(StorageService.class);
        RoomLayoutVerifier verifier = new RoomLayoutVerifier(analyzer, storage);
        byte[] png = {1, 2, 3};
        when(storage.download("generated/x.png")).thenReturn(png);
        when(analyzer.analyze(png)).thenReturn(Optional.of(room("left", SOFA_BACK)));

        assertThat(verifier.verify(room("left", SOFA_BACK), "generated/x.png")).get()
                .extracting(RoomLayoutVerifier.Check::pass).isEqualTo(true);

        when(analyzer.analyze(png)).thenReturn(Optional.empty());
        assertThat(verifier.verify(room("left", SOFA_BACK), "generated/x.png")).isEmpty();

        when(storage.download("generated/y.png")).thenThrow(new RuntimeException("gone"));
        assertThat(verifier.verify(room("left", SOFA_BACK), "generated/y.png")).isEmpty();
    }
}
