package com.designgen.application.room;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns a {@link RoomAnalysis} into the "ROOM LAYOUT TO PRESERVE" text block for the image model. In the experiments
 * this measured layout description was what made the model keep the window, the sofa and the wardrobe where they
 * are (and made "restyle the existing sofa" and "add an armchair" safe in a single generation).
 */
public final class RoomLayoutPromptBuilder {

    private static final Map<String, String> WALL = Map.of(
            "left", "LEFT",
            "right", "RIGHT",
            "back", "BACK (opposite the camera)",
            "front", "FRONT (behind the camera)",
            "center", "CENTER");

    /** categories worth pinning down: the big pieces that define the picture */
    private static final Set<String> PINNED = Set.of("sofa", "storage", "tv_unit", "table", "bed", "armchair", "shelf",
            "desk");

    private RoomLayoutPromptBuilder() {
    }

    /** @return the block (starting with a blank line), or an empty string when there is nothing to pin down */
    public static String build(RoomAnalysis analysis) {
        if (analysis == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (RoomAnalysis.Window w : analysis.windows()) {
            parts.add("a " + w.size() + " window on the " + WALL.getOrDefault(w.wall(), w.wall().toUpperCase()) + " wall");
        }
        for (RoomAnalysis.Item item : analysis.existing()) {
            if (!PINNED.contains(item.category())) {
                continue;
            }
            String name = "storage".equals(item.category()) ? "storage unit (wardrobe/cabinet)"
                    : item.category().replace('_', ' ');
            parts.add(name + " (" + item.frameShare() + ") on the "
                    + WALL.getOrDefault(item.wall(), item.wall().toUpperCase()) + " wall");
        }
        if (parts.isEmpty()) {
            return "";
        }
        return "\n\nROOM LAYOUT TO PRESERVE (measured from the room photo): " + String.join("; ", parts)
                + ". Every one of these stays on the same wall and in the same place relative to the camera, "
                + "and the camera angle and field of view stay the same. "
                + "Do not move the window to another wall, do not mirror or rotate the room.";
    }
}
