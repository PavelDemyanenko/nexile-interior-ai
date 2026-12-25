package com.designgen.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.application.room.RoomAnalysis.FloorZone;
import com.designgen.application.room.RoomAnalysis.Item;
import com.designgen.application.room.RoomAnalysis.WallSpace;
import com.designgen.application.room.RoomAnalysis.Window;

@DisplayName("Room analysis consensus")
class RoomAnalysisConsensusTest {

    private static RoomAnalysis vote(String windowWall, List<Item> items, List<FloorZone> floor) {
        return new RoomAnalysis("living_room", List.of(new Window(windowWall, "large")), List.of(), items, floor,
                List.of(new WallSpace("back", "medium")), "note");
    }

    private static final Item SOFA = new Item("sofa", "back", "large");

    @Test
    @DisplayName("a fact needs a majority: the outvoted window wall is dropped")
    void majorityWins() {
        RoomAnalysis merged = RoomAnalysisConsensus.merge(List.of(
                vote("left", List.of(SOFA), List.of()),
                vote("left", List.of(SOFA), List.of()),
                vote("back", List.of(SOFA), List.of()))).orElseThrow();

        assertThat(merged.windowWalls()).containsExactly("left");
        assertThat(merged.wallsOf("sofa")).containsExactly("back");
    }

    @Test
    @DisplayName("wardrobe and cabinet are voted on as one 'storage' category (the model mixes them up)")
    void storageIsOneCategory() {
        RoomAnalysis merged = RoomAnalysisConsensus.merge(List.of(
                vote("left", List.of(new Item("wardrobe", "right", "large")), List.of()),
                vote("left", List.of(new Item("cabinet", "right", "large")), List.of()),
                vote("left", List.of(new Item("wardrobe", "back", "large")), List.of()))).orElseThrow();

        assertThat(merged.wallsOf("storage")).containsExactly("right");
        assertThat(merged.has("wardrobe")).isFalse();
    }

    @Test
    @DisplayName("an invented item that only one vote reports is not kept")
    void inventedItemDropped() {
        RoomAnalysis merged = RoomAnalysisConsensus.merge(List.of(
                vote("left", List.of(SOFA), List.of()),
                vote("left", List.of(SOFA, new Item("chair", "front", "small")), List.of()),
                vote("left", List.of(SOFA), List.of()))).orElseThrow();

        assertThat(merged.has("chair")).isFalse();
    }

    @Test
    @DisplayName("free floor needs a majority too; disagreeing sizes resolve to the smaller one")
    void freeFloorVoting() {
        RoomAnalysis merged = RoomAnalysisConsensus.merge(List.of(
                vote("left", List.of(SOFA), List.of(new FloorZone("front-left", "medium"), new FloorZone("center", "large"))),
                vote("left", List.of(SOFA), List.of(new FloorZone("front-left", "large"))),
                vote("left", List.of(SOFA), List.of(new FloorZone("front-left", "medium"))))).orElseThrow();

        assertThat(merged.freeFloor()).containsExactly(new FloorZone("front-left", "medium"));
    }

    @Test
    @DisplayName("missing votes are skipped; fewer than two valid votes give no analysis")
    void missingVotes() {
        RoomAnalysis a = vote("left", List.of(SOFA), List.of());

        assertThat(RoomAnalysisConsensus.merge(java.util.Arrays.asList(a, null, a))).isPresent();
        assertThat(RoomAnalysisConsensus.merge(java.util.Arrays.asList(a, null, null))).isEmpty();
        assertThat(RoomAnalysisConsensus.merge(List.of())).isEmpty();
        assertThat(RoomAnalysisConsensus.merge(null)).isEmpty();
    }

    @Test
    @DisplayName("with two valid votes both must agree")
    void twoVotesNeedUnanimity() {
        RoomAnalysis merged = RoomAnalysisConsensus.merge(java.util.Arrays.asList(
                vote("left", List.of(SOFA), List.of()),
                vote("back", List.of(SOFA), List.of()), null)).orElseThrow();

        assertThat(merged.windows()).isEmpty();
        assertThat(merged.wallsOf("sofa")).containsExactly("back");
    }
}
