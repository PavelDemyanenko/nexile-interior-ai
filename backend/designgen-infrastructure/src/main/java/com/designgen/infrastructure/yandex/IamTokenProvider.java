package com.designgen.infrastructure.yandex;

import java.time.Instant;

public interface IamTokenProvider {

    String getToken();

    Instant getExpiresAt();

    void refresh();
}
