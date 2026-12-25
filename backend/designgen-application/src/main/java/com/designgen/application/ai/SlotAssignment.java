package com.designgen.application.ai;

/**
 * The job of one chosen product: its {@link RefRole}, the catalog category of the slot and, for {@link RefRole#ADD},
 * the free-floor zone (e.g. {@code front-left}) it was planned for.
 */
public record SlotAssignment(RefRole role, String category, String zone) {
}
