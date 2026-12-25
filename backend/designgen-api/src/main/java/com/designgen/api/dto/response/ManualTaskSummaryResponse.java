package com.designgen.api.dto.response;

import java.time.LocalDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Everything an operator needs to fulfil a manual generation request by hand,
 * assembled in {@code ManualGenerationService} - not just {@code presetSlug}, but
 * the preset's actual meaning (style/mood/philosophy/keyElements/colorPalette/
 * prompt), the user's own free-text {@code customPrompt}, and a real presigned
 * link to the room photo rather than a raw internal S3 path.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManualTaskSummaryResponse {

  private String taskId;
  private String userId;
  private LocalDateTime createdAt;

  private String imageUrl;
  private String customPrompt;

  private String presetSlug;
  private String presetName;
  private String style;
  private String mood;
  private String philosophy;
  private List<String> keyElements;
  private List<String> colorPalette;
  private String presetPrompt;

  private Integer creditsSpent;
  private String resolution;

  /** Ready-to-paste prompt for an external image generator, built like the app's own generation prompt. */
  private String generationPrompt;
}
