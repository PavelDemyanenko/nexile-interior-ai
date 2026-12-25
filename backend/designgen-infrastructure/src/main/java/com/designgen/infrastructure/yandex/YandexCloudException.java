package com.designgen.infrastructure.yandex;

public class YandexCloudException extends RuntimeException {

    public YandexCloudException(String message) {
        super(message);
    }

    public YandexCloudException(String message, Throwable cause) {
        super(message, cause);
    }
}
