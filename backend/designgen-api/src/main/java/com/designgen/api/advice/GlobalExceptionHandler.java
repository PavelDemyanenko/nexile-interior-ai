package com.designgen.api.advice;

import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.designgen.api.dto.response.ErrorResponse;
import com.designgen.api.security.InvalidTokenException;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(BusinessException.class)
  public ResponseEntity<ErrorResponse> handleBusinessException(
      BusinessException ex, WebRequest request) {
    log.warn("Business exception: {} | code={}", ex.getMessage(), ex.getCode());
    HttpStatus status = mapErrorCodeToStatus(ex.getCode());
    return ResponseEntity.status(status)
        .body(
            ErrorResponse.of(
                ex.getMessage(),
                ex.getCode() != null ? ex.getCode() : ErrorCodes.INVALID_INPUT,
                status.value(),
                request.getDescription(false)));
  }

  @ExceptionHandler(InvalidTokenException.class)
  public ResponseEntity<ErrorResponse> handleInvalidToken(
      InvalidTokenException ex, WebRequest request) {
    log.warn("Invalid token: {}", ex.getMessage());
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(
            ErrorResponse.of(
                ex.getMessage(),
                ErrorCodes.INVALID_TOKEN,
                HttpStatus.UNAUTHORIZED.value(),
                request.getDescription(false)));
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ErrorResponse> handleAccessDenied(
      AccessDeniedException ex, WebRequest request) {
    log.warn("Access denied: {}", ex.getMessage());
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(
            ErrorResponse.of(
                "Access denied",
                ErrorCodes.AUTHORIZATION_FAILED,
                HttpStatus.FORBIDDEN.value(),
                request.getDescription(false)));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ErrorResponse> handleValidationException(
      MethodArgumentNotValidException ex, WebRequest request) {
    String errors =
        ex.getBindingResult().getFieldErrors().stream()
            .map(FieldError::getDefaultMessage)
            .collect(Collectors.joining(", "));

    log.warn("Validation error: {}", errors);
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(
            ErrorResponse.of(
                "Validation failed: " + errors,
                ErrorCodes.INVALID_INPUT,
                HttpStatus.BAD_REQUEST.value(),
                request.getDescription(false)));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ErrorResponse> handleIllegalArgument(
      IllegalArgumentException ex, WebRequest request) {
    log.warn("Illegal argument: {}", ex.getMessage());
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(
            ErrorResponse.of(
                ex.getMessage(),
                ErrorCodes.INVALID_INPUT,
                HttpStatus.BAD_REQUEST.value(),
                request.getDescription(false)));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ErrorResponse> handleNoResourceFound(
      NoResourceFoundException ex, WebRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(
            ErrorResponse.of(
                "Resource not found",
                "NOT_FOUND",
                HttpStatus.NOT_FOUND.value(),
                request.getDescription(false)));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleGenericException(Exception ex, WebRequest request) {
    log.error("Unexpected error", ex);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(
            ErrorResponse.of(
                "Internal server error",
                "INTERNAL_ERROR",
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                request.getDescription(false)));
  }

  private HttpStatus mapErrorCodeToStatus(String code) {
    if (code == null) {
      return HttpStatus.BAD_REQUEST;
    }
    return switch (code) {
      case ErrorCodes.AUTHENTICATION_FAILED, ErrorCodes.INVALID_TOKEN -> HttpStatus.UNAUTHORIZED;
      case ErrorCodes.AUTHORIZATION_FAILED, ErrorCodes.FEATURE_DISABLED, ErrorCodes.ACCOUNT_REQUIRED ->
          HttpStatus.FORBIDDEN;
      case ErrorCodes.USER_NOT_FOUND, ErrorCodes.TASK_NOT_FOUND, ErrorCodes.PRODUCT_NOT_FOUND,
              ErrorCodes.ORDER_NOT_FOUND, ErrorCodes.PRESET_NOT_FOUND -> HttpStatus.NOT_FOUND;
      case ErrorCodes.MANUAL_GENERATION_ALREADY_USED, ErrorCodes.MANUAL_TASK_ALREADY_RESOLVED ->
          HttpStatus.CONFLICT;
      case ErrorCodes.FREE_GENERATION_LIMIT_REACHED -> HttpStatus.TOO_MANY_REQUESTS;
      default -> HttpStatus.BAD_REQUEST;
    };
  }
}
