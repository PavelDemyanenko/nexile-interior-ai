package com.designgen.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.designgen.domain.model.Resolution;
import com.designgen.shared.validation.PromptLimits;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for both manually-fulfilled generation flows: the one-time free (0 CR) claim
 * (which ignores {@code resolution}, fixed to 1K on the backend) and the paid, uncapped variant
 * (which uses {@code resolution} to price the request - see {@code ManualGenerationService}). The
 * photo is uploaded beforehand via the existing {@code POST /api/v1/uploads} endpoint, same as a
 * normal generation.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManualGenerationRequest {

  @NotBlank(message = "Image path is required")
  private String imagePath;

  private String presetSlug;

  @Size(max = PromptLimits.CUSTOM_PROMPT_MAX_LENGTH, message = "Custom prompt must be at most 1000 characters")
  private String customPrompt;

  private Resolution resolution;
}
