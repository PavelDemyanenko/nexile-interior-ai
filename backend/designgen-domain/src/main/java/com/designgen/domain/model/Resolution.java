package com.designgen.domain.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;

public enum Resolution {

    @JsonProperty("1K") RES_1K("1K"),
    @JsonProperty("2K") RES_2K("2K"),
    @JsonProperty("4K") RES_4K("4K");

    private final String code;

    Resolution(String code) {
        this.code = code;
    }

    @JsonValue
    public String getCode() {
        return code;
    }

    @JsonCreator
    public static Resolution fromCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String trimmed = code.trim();
        for (Resolution r : values()) {
            if (r.code.equalsIgnoreCase(trimmed) || r.name().equalsIgnoreCase(trimmed)) {
                return r;
            }
        }
        throw new IllegalArgumentException("Unknown resolution: " + code);
    }
}
