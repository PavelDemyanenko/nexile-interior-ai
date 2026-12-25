package com.designgen.api.dto.response;

import java.time.LocalDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PresetResponse {

  private Long id;
  private String name;
  private String slug;
  private String description;
  private String prompt;
  private String negativePrompt;
  private List<String> removeKeywords;
  private String style;
  private List<String> colorPalette;
  private String mood;
  private String roomType;
  private String categoryGroup;
  private String imageUrl;
  private String philosophy;
  private List<String> keyElements;
  private List<String> galleryImages;
  private Integer usageCount;
  private Boolean active;
  private Boolean premium;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
