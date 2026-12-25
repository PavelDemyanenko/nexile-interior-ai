package com.designgen.infrastructure.push;

import lombok.extern.slf4j.Slf4j;

/** No-op push transport for local dev without real provider credentials (push.enabled=false). */
@Slf4j
public class LoggingPushService implements PushService {

    @Override
    public boolean sendToToken(String token, String platform, PushMessage message) {
        log.info("[PUSH][DEV] Would send to platform={}, title={}, body={}, data={}",
                platform, message.getTitle(), message.getBody(), message.getData());
        return true;
    }
}
