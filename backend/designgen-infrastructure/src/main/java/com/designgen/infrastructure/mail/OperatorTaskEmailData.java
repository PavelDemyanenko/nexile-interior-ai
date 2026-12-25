package com.designgen.infrastructure.mail;

/**
 * "A manual generation is waiting for the operator" - sent to the operator's own mailbox, never to the user.
 * Deliberately carries no personal data about the user: the task id is enough to find it in the admin console.
 *
 * @param taskId        id of the {@code AWAITING_OPERATOR} task
 * @param paid          {@code true} for the paid manual generation, {@code false} for the free one
 * @param presetSlug    chosen style, may be {@code null}
 * @param resolution    requested resolution label (e.g. {@code RES_1K})
 * @param creditsSpent  credits charged for a paid task, {@code null}/0 for a free one
 * @param adminUrl      link to the admin console (manual tasks list), may be blank
 */
public record OperatorTaskEmailData(
        String taskId, boolean paid, String presetSlug, String resolution, Integer creditsSpent, String adminUrl) {
}
