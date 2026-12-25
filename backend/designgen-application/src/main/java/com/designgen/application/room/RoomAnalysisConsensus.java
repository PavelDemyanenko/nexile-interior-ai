package com.designgen.application.room;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Merges several analyses of the same photo into one. A single vision analysis is noisy even at
 * {@code temperature=0} (the same photo gave "wardrobe on the right wall" once and "on the back wall, plus an
 * invented chair" the next time), so a fact is kept only when a majority of the valid votes agree. Fewer than two
 * valid votes give no analysis at all - callers then fall back to the behaviour without room knowledge.
 */
public final class RoomAnalysisConsensus {

    /** wardrobe and cabinet are told apart inconsistently by the model - vote on them as one category. */
    static final String STORAGE = "storage";

    private RoomAnalysisConsensus() {
    }

    static String normalize(String category) {
        return "wardrobe".equals(category) || "cabinet".equals(category) ? STORAGE : category;
    }

    public static Optional<RoomAnalysis> merge(List<RoomAnalysis> votes) {
        List<RoomAnalysis> valid = votes == null ? List.of() : votes.stream().filter(v -> v != null).toList();
        int n = valid.size();
        if (n < 2) {
            return Optional.empty();
        }
        int need = n / 2 + 1;

        String roomType = mode(valid.stream().map(RoomAnalysis::roomType).toList()).orElse("other");

        // windows: wall with a majority of votes; size = the most common one
        Map<String, List<String>> windowSizes = new LinkedHashMap<>();
        Map<String, Integer> windowVotes = new LinkedHashMap<>();
        for (RoomAnalysis a : valid) {
            for (String wall : a.windowWalls()) {
                windowVotes.merge(wall, 1, Integer::sum);
            }
            for (RoomAnalysis.Window w : a.windows()) {
                windowSizes.computeIfAbsent(w.wall(), k -> new ArrayList<>()).add(w.size());
            }
        }
        List<RoomAnalysis.Window> windows = new ArrayList<>();
        windowVotes.forEach((wall, c) -> {
            if (c >= need) {
                windows.add(new RoomAnalysis.Window(wall, mode(windowSizes.get(wall)).orElse("medium")));
            }
        });

        Map<String, Integer> doorVotes = new LinkedHashMap<>();
        for (RoomAnalysis a : valid) {
            a.doors().stream().map(RoomAnalysis.Door::wall).distinct().forEach(w -> doorVotes.merge(w, 1, Integer::sum));
        }
        List<RoomAnalysis.Door> doors = new ArrayList<>();
        doorVotes.forEach((wall, c) -> {
            if (c >= need) {
                doors.add(new RoomAnalysis.Door(wall));
            }
        });

        // existing items: (normalized category, wall) with a majority; frameShare = the most common one
        Map<String, Integer> itemVotes = new LinkedHashMap<>();
        Map<String, List<String>> itemShares = new LinkedHashMap<>();
        for (RoomAnalysis a : valid) {
            a.existing().stream().map(i -> normalize(i.category()) + "|" + i.wall()).distinct()
                    .forEach(k -> itemVotes.merge(k, 1, Integer::sum));
            for (RoomAnalysis.Item i : a.existing()) {
                itemShares.computeIfAbsent(normalize(i.category()) + "|" + i.wall(), k -> new ArrayList<>())
                        .add(i.frameShare());
            }
        }
        List<RoomAnalysis.Item> existing = new ArrayList<>();
        itemVotes.forEach((key, c) -> {
            if (c >= need) {
                String[] p = key.split("\\|");
                existing.add(new RoomAnalysis.Item(p[0], p[1], mode(itemShares.get(key)).orElse("medium")));
            }
        });

        List<RoomAnalysis.FloorZone> freeFloor = voteSized(valid, RoomAnalysis::freeFloor,
                RoomAnalysis.FloorZone::zone, RoomAnalysis.FloorZone::size, need, RoomAnalysis.FloorZone::new);
        List<RoomAnalysis.WallSpace> freeWall = voteSized(valid, RoomAnalysis::freeWall,
                RoomAnalysis.WallSpace::wall, RoomAnalysis.WallSpace::size, need, RoomAnalysis.WallSpace::new);

        String note = valid.stream().map(RoomAnalysis::note).filter(s -> s != null && !s.isBlank()).findFirst()
                .orElse(null);
        return Optional.of(new RoomAnalysis(roomType, windows, doors, existing, freeFloor, freeWall, note));
    }

    private static <T> List<T> voteSized(List<RoomAnalysis> valid, Function<RoomAnalysis, List<T>> list,
                                         Function<T, String> key, Function<T, String> size, int need,
                                         java.util.function.BiFunction<String, String, T> make) {
        Map<String, Integer> votes = new LinkedHashMap<>();
        Map<String, List<String>> sizes = new LinkedHashMap<>();
        for (RoomAnalysis a : valid) {
            list.apply(a).stream().map(key).distinct().forEach(k -> votes.merge(k, 1, Integer::sum));
            for (T t : list.apply(a)) {
                sizes.computeIfAbsent(key.apply(t), k -> new ArrayList<>()).add(size.apply(t));
            }
        }
        List<T> out = new ArrayList<>();
        votes.forEach((k, c) -> {
            if (c >= need) {
                // a zone counts as free only as big as the agreeing votes: take the smallest of the two most common
                out.add(make.apply(k, mode(sizes.get(k)).orElse("small")));
            }
        });
        return out;
    }

    /** Most common value; ties resolve to the smaller size for determinism and caution. */
    private static Optional<String> mode(List<String> values) {
        if (values == null || values.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        values.stream().filter(v -> v != null).forEach(v -> counts.merge(v, 1, Integer::sum));
        return counts.entrySet().stream()
                .max(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
                        .thenComparingInt(e -> -RoomAnalysis.sizeRank(e.getKey())))
                .map(Map.Entry::getKey);
    }
}
