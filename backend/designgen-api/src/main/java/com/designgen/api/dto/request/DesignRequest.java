package com.designgen.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.designgen.domain.model.GenerationMode;
import com.designgen.domain.model.Resolution;
import com.designgen.shared.validation.PromptLimits;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DesignRequest {

  @NotBlank(message = "Image path is required")
  private String imagePath;

  @Size(max = PromptLimits.CUSTOM_PROMPT_MAX_LENGTH, message = "Custom prompt must be at most 1000 characters")
  private String customPrompt;

  private String presetSlug;

  private Resolution resolution;

  private GenerationMode mode;
}
