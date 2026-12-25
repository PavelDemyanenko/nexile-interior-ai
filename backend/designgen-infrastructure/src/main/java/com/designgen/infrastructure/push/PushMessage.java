package com.designgen.infrastructure.push;

import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Content for one push notification. {@code data} carries e.g. taskId/type for deep-linking. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PushMessage {
    private String title;
    private String body;
    @Builder.Default
    private Map<String, String> data = Map.of();
}
