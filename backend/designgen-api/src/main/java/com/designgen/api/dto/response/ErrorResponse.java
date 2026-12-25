package com.designgen.api.dto.response;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {

  private String message;
  private String code;
  private int status;
  private Instant timestamp;
  private String path;

  public static ErrorResponse of(String message, String code, int status, String path) {
    return ErrorResponse.builder()
        .message(message)
        .code(code)
        .status(status)
        .timestamp(Instant.now())
        .path(path)
        .build();
  }
}
