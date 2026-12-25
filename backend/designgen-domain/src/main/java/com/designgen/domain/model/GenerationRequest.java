package com.designgen.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerationRequest {

    private String id;
    private String prompt;
    private Resolution resolution;
    private GenerationMode mode;
    private String userId;
}
