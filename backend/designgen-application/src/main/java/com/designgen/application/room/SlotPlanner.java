package com.designgen.application.room;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.designgen.application.ai.RefRole;

/**
 * Decides, from what the room analysis found, which products to use and how - instead of taking the three nearest
 * anchors by meaning. What the experiments showed: pictures of big furniture confuse the image model unless the
 * measured room layout is in the prompt, small decor never does, and a piece that has nowhere to stand is better
 * offered as a suggestion than forced into the picture.
 *
 * <ul>
 *   <li><b>REPLACE</b> (at most one): the room already has its main piece (living room: sofa, bedroom: bed, dining
 *       room/kitchen: table, office: desk) and that category is enabled - restyle it in place.</li>
 *   <li><b>ADD</b>: a missing main piece needs a {@code large} free floor zone; a second seat (living room: armchair)
 *       needs a zone of at least {@code room-analysis.add.min-zone-size}.</li>
 *   <li><b>DECOR</b> (three): art / floor lamp / shelf where there is free wall or floor, else textiles and decor.</li>
 *   <li><b>RECOMMEND</b> (up to three): furniture categories that did not fit - suggestions only.</li>
 * </ul>
 */
@Component
public class SlotPlanner {

    public record Slot(RefRole role, String category, String zone) {}

    public record RefPlan(List<Slot> slots) {
        public RefPlan {
            slots = List.copyOf(slots);
        }

        /** slots whose product photo is sent to the image model */
        public List<Slot> references() {
            return slots.stream().filter(s -> s.role() != RefRole.RECOMMEND).toList();
        }

        public List<Slot> recommendations() {
            return slots.stream().filter(s -> s.role() == RefRole.RECOMMEND).toList();
        }
    }

    private static final Map<String, String> MAIN_PIECE = Map.of(
            "living_room", "sofa", "bedroom", "bed", "kids_room", "bed",
            "dining_room", "table", "kitchen", "table", "office", "desk");
    private static final Map<String, String> SECOND_PIECE = Map.of("living_room", "armchair");
    private static final Map<String, List<String>> RECOMMEND = Map.of(
            "living_room", List.of("armchair", "table", "chair"),
            "bedroom", List.of("cabinet", "table", "chair"),
            "kids_room", List.of("cabinet", "table", "chair"),
            "dining_room", List.of("chair", "cabinet", "shelf"),
            "kitchen", List.of("chair", "cabinet", "shelf"),
            "office", List.of("chair", "cabinet", "shelf"));
    private static final List<String> DEFAULT_RECOMMEND = List.of("armchair", "table", "cabinet");
    private static final int DECOR_SLOTS = 3;
    private static final int RECOMMEND_SLOTS = 3;

    private final Set<String> replaceCategories;
    private final boolean addEnabled;
    private final String minZoneSize;

    public SlotPlanner(@Value("${room-analysis.replace.categories:sofa}") List<String> replaceCategories,
                       @Value("${room-analysis.add.enabled:true}") boolean addEnabled,
                       @Value("${room-analysis.add.min-zone-size:medium}") String minZoneSize) {
        this.replaceCategories = Set.copyOf(replaceCategories);
        this.addEnabled = addEnabled;
        this.minZoneSize = minZoneSize;
    }

    public RefPlan plan(RoomAnalysis analysis) {
        List<Slot> slots = new ArrayList<>();
        Set<String> used = new HashSet<>();
        String roomType = analysis.roomType() == null ? "other" : analysis.roomType();

        String main = MAIN_PIECE.get(roomType);
        if (main != null) {
            boolean present = analysis.existing().stream()
                    .anyMatch(i -> main.equals(i.category()) && RoomAnalysis.sizeRank(i.frameShare()) >= 1);
            String catalog = catalogCategory(main);
            if (present && replaceCategories.contains(main)) {
                slots.add(new Slot(RefRole.REPLACE, catalog, null));
                used.add(catalog);
            } else if (!present && addEnabled) {
                String zone = bestZone(analysis, "large");
                if (zone != null) {
                    slots.add(new Slot(RefRole.ADD, catalog, zone));
                    used.add(catalog);
                }
            }
            String second = SECOND_PIECE.get(roomType);
            if (addEnabled && present && second != null && !analysis.has(second)) {
                String zone = bestZone(analysis, minZoneSize);
                if (zone != null) {
                    slots.add(new Slot(RefRole.ADD, second, zone));
                    used.add(second);
                }
            }
        }

        boolean freeWall = !analysis.freeWall().isEmpty();
        boolean freeFloor = !analysis.freeFloor().isEmpty();
        List<String> decor = new ArrayList<>();
        if (freeWall) decor.add("art");
        if (freeFloor || freeWall) decor.add("lighting");
        if (freeWall) decor.add("shelf");
        decor.add("textile");
        decor.add("decor");
        if (freeFloor) decor.add("plant");
        decor.stream().limit(DECOR_SLOTS).forEach(c -> {
            slots.add(new Slot(RefRole.DECOR, c, null));
            used.add(c);
        });

        RECOMMEND.getOrDefault(roomType, DEFAULT_RECOMMEND).stream()
                .filter(c -> !used.contains(c)).limit(RECOMMEND_SLOTS)
                .forEach(c -> slots.add(new Slot(RefRole.RECOMMEND, c, null)));
        return new RefPlan(slots);
    }

    /** the catalog has no separate desk category */
    private static String catalogCategory(String analysisCategory) {
        return "desk".equals(analysisCategory) ? "table" : analysisCategory;
    }

    /** the biggest free floor zone of at least {@code minSize}; the first listed wins a tie */
    private static String bestZone(RoomAnalysis analysis, String minSize) {
        int min = RoomAnalysis.sizeRank(minSize);
        String best = null;
        int bestRank = -1;
        for (RoomAnalysis.FloorZone z : analysis.freeFloor()) {
            int rank = RoomAnalysis.sizeRank(z.size());
            if (rank >= min && rank > bestRank) {
                best = z.zone();
                bestRank = rank;
            }
        }
        return best;
    }
}
