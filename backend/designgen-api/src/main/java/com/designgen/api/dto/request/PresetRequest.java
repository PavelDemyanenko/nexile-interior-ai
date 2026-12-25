package com.designgen.api.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PresetRequest {

  @NotBlank(message = "Name is required")
  @Size(max = 100)
  private String name;

  @NotBlank(message = "Slug is required")
  @Size(max = 100)
  private String slug;

  @Size(max = 500)
  private String description;

  @NotBlank(message = "Prompt is required")
  private String prompt;

  private String negativePrompt;

  private List<String> removeKeywords;

  @NotBlank(message = "Style is required")
  private String style;

  private List<String> colorPalette;

  private String mood;

  private String roomType;

  private Boolean premium;
}
