package com.designgen.api.mapper;

import org.springframework.stereotype.Component;

import com.designgen.api.dto.request.PresetRequest;
import com.designgen.api.dto.response.PresetResponse;
import com.designgen.domain.model.DesignPreset;

@Component
public class PresetMapper {

  public PresetResponse toResponse(DesignPreset preset) {
    if (preset == null) {
      return null;
    }

    return PresetResponse.builder()
        .id(preset.getId())
        .name(preset.getName())
        .slug(preset.getSlug())
        .description(preset.getDescription())
        .prompt(preset.getPrompt())
        .negativePrompt(preset.getNegativePrompt())
        .removeKeywords(preset.getRemoveKeywords())
        .style(preset.getStyle())
        .colorPalette(preset.getColorPalette())
        .mood(preset.getMood())
        .roomType(preset.getRoomType())
        .categoryGroup(preset.getCategoryGroup())
        .imageUrl(preset.getImageUrl())
        .philosophy(preset.getPhilosophy())
        .keyElements(preset.getKeyElements())
        .galleryImages(preset.getGalleryImages())
        .usageCount(preset.getUsageCount())
        .active(preset.getActive())
        .premium(preset.getPremium())
        .createdAt(preset.getCreatedAt())
        .updatedAt(preset.getUpdatedAt())
        .build();
  }

  public DesignPreset toEntity(PresetRequest request) {
    if (request == null) {
      return null;
    }

    return DesignPreset.builder()
        .name(request.getName())
        .slug(request.getSlug())
        .description(request.getDescription())
        .prompt(request.getPrompt())
        .negativePrompt(request.getNegativePrompt())
        .removeKeywords(request.getRemoveKeywords())
        .style(request.getStyle())
        .colorPalette(request.getColorPalette())
        .mood(request.getMood())
        .roomType(request.getRoomType())
        .premium(request.getPremium() != null ? request.getPremium() : false)
        .build();
  }
}
