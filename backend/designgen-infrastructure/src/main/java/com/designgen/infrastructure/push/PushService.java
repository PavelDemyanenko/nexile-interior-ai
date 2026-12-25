package com.designgen.infrastructure.push;

public interface PushService {

    /**
     * Sends to one device token. Returns {@code false} if the token is dead/invalid (unregistered,
     * malformed) - the caller should delete it - or {@code true} on any other outcome (including a
     * transient send failure, which is logged and swallowed rather than surfaced, exactly like
     * {@code EmailService} failures never break the completion flow they're a side effect of).
     */
    boolean sendToToken(String token, String platform, PushMessage message);
}
