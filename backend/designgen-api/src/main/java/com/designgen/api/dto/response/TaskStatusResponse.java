package com.designgen.api.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskStatusResponse {

  private String taskId;
  private String status;
  private int progress;
  private String error;
  private String errorCode;
  private String finalImagePath;
}
