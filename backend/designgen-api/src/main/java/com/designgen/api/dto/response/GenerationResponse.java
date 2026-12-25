package com.designgen.api.dto.response;

import java.time.LocalDateTime;

import com.designgen.domain.model.DesignGeneration;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerationResponse {

    private String generationId;
    private String taskId;
    private String presetSlug;
    private String presetName;
    private String categoryGroup;
    private String imagePath;
    private String thumbnailPath;
    private String style;
    private String mood;
    private String roomType;
    private String description;
    private Integer creditsSpent;
    private Double qualityScore;
    private LocalDateTime createdAt;

    public static GenerationResponse from(DesignGeneration gen) {
        if (gen == null) return null;
        return GenerationResponse.builder()
                .generationId(gen.getGenerationId())
                .taskId(gen.getTaskId())
                .presetSlug(gen.getPresetSlug())
                .categoryGroup(gen.getCategoryGroup())
                .imagePath(gen.getImagePath())
                .thumbnailPath(gen.getThumbnailPath())
                .style(gen.getStyle())
                .mood(gen.getMood())
                .roomType(gen.getRoomType())
                .description(gen.getDescription())
                .creditsSpent(gen.getCreditsSpent())
                .qualityScore(gen.getQualityScore())
                .createdAt(gen.getCreatedAt())
                .build();
    }
}
