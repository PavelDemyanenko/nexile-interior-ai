package com.designgen.api.dto.response;

import java.util.List;

import com.designgen.application.service.PresetImageUploadResult;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PresetImageUploadResponse {

    private String slug;
    private String imageUrl;
    private List<String> galleryImages;

    public static PresetImageUploadResponse from(PresetImageUploadResult result) {
        return PresetImageUploadResponse.builder()
                .slug(result.slug())
                .imageUrl(result.imageUrl())
                .galleryImages(result.galleryImages())
                .build();
    }
}
