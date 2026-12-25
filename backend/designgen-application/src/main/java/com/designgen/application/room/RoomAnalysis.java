package com.designgen.application.room;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * What a vision model sees in a room photo: walls are relative to the camera ({@code back} = the wall
 * opposite the camera). Produced by {@link RoomAnalyzer}; several noisy single analyses are merged by
 * {@link RoomAnalysisConsensus}, whose output uses the normalized categories (wardrobe/cabinet -> {@code storage}).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RoomAnalysis(
        String roomType,
        List<Window> windows,
        List<Door> doors,
        List<Item> existing,
        List<FloorZone> freeFloor,
        List<WallSpace> freeWall,
        String note) {

    public static final List<String> SIZES = List.of("small", "medium", "large");

    public RoomAnalysis {
        windows = windows != null ? List.copyOf(windows) : List.of();
        doors = doors != null ? List.copyOf(doors) : List.of();
        existing = existing != null ? List.copyOf(existing) : List.of();
        freeFloor = freeFloor != null ? List.copyOf(freeFloor) : List.of();
        freeWall = freeWall != null ? List.copyOf(freeWall) : List.of();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Window(String wall, String size) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Door(String wall) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(String category, String wall, String frameShare) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FloorZone(String zone, String size) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WallSpace(String wall, String size) {}

    public Set<String> windowWalls() {
        return windows.stream().map(Window::wall).collect(Collectors.toSet());
    }

    public Set<String> wallsOf(String category) {
        return existing.stream().filter(i -> category.equals(i.category())).map(Item::wall)
                .collect(Collectors.toSet());
    }

    public boolean has(String category) {
        return existing.stream().anyMatch(i -> category.equals(i.category()));
    }

    public static int sizeRank(String size) {
        int i = SIZES.indexOf(size);
        return i < 0 ? 0 : i;
    }
}
