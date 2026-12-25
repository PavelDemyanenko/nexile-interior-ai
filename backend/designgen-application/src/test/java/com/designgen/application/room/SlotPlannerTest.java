package com.designgen.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.application.ai.RefRole;
import com.designgen.application.room.RoomAnalysis.FloorZone;
import com.designgen.application.room.RoomAnalysis.Item;
import com.designgen.application.room.RoomAnalysis.WallSpace;
import com.designgen.application.room.SlotPlanner.RefPlan;
import com.designgen.application.room.SlotPlanner.Slot;

@DisplayName("Reference slot planner")
class SlotPlannerTest {

    private final SlotPlanner planner = new SlotPlanner(List.of("sofa"), true, "medium");

    private static RoomAnalysis room(String type, List<Item> items, List<FloorZone> floor, List<WallSpace> wall) {
        return new RoomAnalysis(type, List.of(new RoomAnalysis.Window("left", "large")), List.of(), items, floor, wall, null);
    }

    private static List<String> cats(RefPlan plan, RefRole role) {
        return plan.slots().stream().filter(s -> s.role() == role).map(Slot::category).toList();
    }

    @Test
    @DisplayName("living room with a sofa: restyle it in place, armchair into the free zone, 3 decor items, the rest as suggestions")
    void livingRoomWithSofa() {
        RefPlan plan = planner.plan(room("living_room",
                List.of(new Item("sofa", "back", "large"), new Item("storage", "right", "large")),
                List.of(new FloorZone("front-left", "medium")), List.of(new WallSpace("back", "medium"))));

        assertThat(cats(plan, RefRole.REPLACE)).containsExactly("sofa");
        assertThat(plan.slots()).contains(new Slot(RefRole.ADD, "armchair", "front-left"));
        assertThat(cats(plan, RefRole.DECOR)).containsExactly("art", "lighting", "shelf");
        assertThat(cats(plan, RefRole.RECOMMEND)).containsExactly("table", "chair"); // armchair is already placed
        assertThat(plan.references()).hasSize(5);
    }

    @Test
    @DisplayName("no free floor and no free wall: no furniture is added, only textile and decor stay; all furniture is only suggested")
    void tightRoom() {
        RefPlan plan = planner.plan(room("living_room", List.of(new Item("sofa", "back", "large")), List.of(), List.of()));

        assertThat(cats(plan, RefRole.ADD)).isEmpty();
        assertThat(cats(plan, RefRole.DECOR)).containsExactly("textile", "decor");
        assertThat(cats(plan, RefRole.RECOMMEND)).containsExactly("armchair", "table", "chair");
    }

    @Test
    @DisplayName("an empty room gets its missing main piece only in a LARGE zone; a medium zone is not enough")
    void emptyRoom() {
        RoomAnalysis withLarge = room("living_room", List.of(), List.of(new FloorZone("center", "large")), List.of());
        RoomAnalysis withMedium = room("living_room", List.of(), List.of(new FloorZone("center", "medium")), List.of());

        assertThat(planner.plan(withLarge).slots()).contains(new Slot(RefRole.ADD, "sofa", "center"));
        assertThat(cats(planner.plan(withLarge), RefRole.REPLACE)).isEmpty();
        assertThat(cats(planner.plan(withMedium), RefRole.ADD)).isEmpty();
    }

    @Test
    @DisplayName("the biggest free zone wins; zones below the minimum are ignored")
    void zoneChoice() {
        RefPlan plan = planner.plan(room("living_room", List.of(new Item("sofa", "back", "large")),
                List.of(new FloorZone("front-left", "small"), new FloorZone("front-right", "medium"),
                        new FloorZone("center", "large")), List.of()));

        assertThat(plan.slots()).contains(new Slot(RefRole.ADD, "armchair", "center"));
        assertThat(new SlotPlanner(List.of("sofa"), true, "large")
                .plan(room("living_room", List.of(new Item("sofa", "back", "large")),
                        List.of(new FloorZone("front-right", "medium")), List.of())).slots())
                .noneMatch(s -> s.role() == RefRole.ADD);
    }

    @Test
    @DisplayName("only enabled categories are replaced; other main pieces (bed, table) wait for validation")
    void replaceIsConfigurable() {
        RoomAnalysis bedroom = room("bedroom", List.of(new Item("bed", "back", "large")), List.of(), List.of());

        assertThat(cats(planner.plan(bedroom), RefRole.REPLACE)).isEmpty();
        assertThat(cats(new SlotPlanner(List.of("sofa", "bed"), true, "medium").plan(bedroom), RefRole.REPLACE))
                .containsExactly("bed");
        assertThat(cats(new SlotPlanner(List.of("sofa", "desk"), true, "medium")
                .plan(room("office", List.of(new Item("desk", "left", "large")), List.of(), List.of())), RefRole.REPLACE))
                .containsExactly("table"); // the catalog has no desk category
    }

    @Test
    @DisplayName("adding can be switched off")
    void addDisabled() {
        RefPlan plan = new SlotPlanner(List.of("sofa"), false, "medium").plan(room("living_room",
                List.of(new Item("sofa", "back", "large")), List.of(new FloorZone("center", "large")), List.of()));

        assertThat(cats(plan, RefRole.ADD)).isEmpty();
        assertThat(cats(plan, RefRole.REPLACE)).containsExactly("sofa");
    }

    @Test
    @DisplayName("an unknown room type still gets decor and default suggestions, never an empty plan")
    void otherRoom() {
        RefPlan plan = planner.plan(room("other", List.of(), List.of(), List.of()));

        assertThat(cats(plan, RefRole.DECOR)).isNotEmpty();
        assertThat(cats(plan, RefRole.RECOMMEND)).containsExactly("armchair", "table", "cabinet");
    }
}
