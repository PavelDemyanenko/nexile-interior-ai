package com.designgen.api.advice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.WebRequest;

import com.designgen.api.dto.response.ErrorResponse;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;

@DisplayName("GlobalExceptionHandler unit tests")
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final WebRequest webRequest = mock(WebRequest.class);

    @Nested
    @DisplayName("BusinessException → HTTP status mapping")
    class ErrorCodeMapping {

        @Test
        @DisplayName("AUTHENTICATION_FAILED → 401")
        void shouldMapAuthenticationFailedToUnauthorized() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("bad creds", ErrorCodes.AUTHENTICATION_FAILED), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(response.getBody().getCode()).isEqualTo(ErrorCodes.AUTHENTICATION_FAILED);
        }

        @Test
        @DisplayName("INVALID_TOKEN → 401")
        void shouldMapInvalidTokenToUnauthorized() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("expired", ErrorCodes.INVALID_TOKEN), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        @DisplayName("AUTHORIZATION_FAILED → 403")
        void shouldMapAuthorizationFailedToForbidden() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("not owner", ErrorCodes.AUTHORIZATION_FAILED), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("USER_NOT_FOUND → 404")
        void shouldMapUserNotFoundToNotFound() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("no user", ErrorCodes.USER_NOT_FOUND), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("TASK_NOT_FOUND → 404")
        void shouldMapTaskNotFoundToNotFound() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("no task", ErrorCodes.TASK_NOT_FOUND), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("ORDER_NOT_FOUND → 404")
        void shouldMapOrderNotFoundToNotFound() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("no order", ErrorCodes.ORDER_NOT_FOUND), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("PRESET_NOT_FOUND → 404")
        void shouldMapPresetNotFoundToNotFound() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("no preset", ErrorCodes.PRESET_NOT_FOUND), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("PRODUCT_NOT_FOUND → 404")
        void shouldMapProductNotFoundToNotFound() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("no product", ErrorCodes.PRODUCT_NOT_FOUND), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("QUOTA_EXCEEDED → 400 (default)")
        void shouldMapQuotaExceededToBadRequest() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("exceeded", ErrorCodes.QUOTA_EXCEEDED), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        @DisplayName("RESOLUTION_NOT_ALLOWED → 400 (default)")
        void shouldMapResolutionNotAllowedToBadRequest() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("no 4K", ErrorCodes.RESOLUTION_NOT_ALLOWED), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        @DisplayName("INVALID_INPUT → 400 (default)")
        void shouldMapInvalidInputToBadRequest() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("bad input", ErrorCodes.INVALID_INPUT), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        @DisplayName("null code → 400")
        void shouldMapNullCodeToBadRequest() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("msg", null), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getCode()).isEqualTo(ErrorCodes.INVALID_INPUT);
        }

        @Test
        @DisplayName("unknown code → 400 (default)")
        void shouldMapUnknownCodeToBadRequest() {
            ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                    new BusinessException("msg", "UNKNOWN_9999"), webRequest);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Test
    @DisplayName("InvalidTokenException → 401")
    void shouldHandleInvalidTokenException() {
        ResponseEntity<ErrorResponse> response = handler.handleInvalidToken(
                new com.designgen.api.security.InvalidTokenException("bad token"), webRequest);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().getCode()).isEqualTo(ErrorCodes.INVALID_TOKEN);
    }

    @Test
    @DisplayName("AccessDeniedException → 403")
    void shouldHandleAccessDenied() {
        ResponseEntity<ErrorResponse> response = handler.handleAccessDenied(
                new org.springframework.security.access.AccessDeniedException("denied"), webRequest);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().getCode()).isEqualTo(ErrorCodes.AUTHORIZATION_FAILED);
    }

    @Test
    @DisplayName("IllegalArgumentException → 400")
    void shouldHandleIllegalArgument() {
        ResponseEntity<ErrorResponse> response = handler.handleIllegalArgument(
                new IllegalArgumentException("bad arg"), webRequest);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("generic Exception → 500")
    void shouldHandleGenericException() {
        ResponseEntity<ErrorResponse> response = handler.handleGenericException(
                new RuntimeException("boom"), webRequest);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().getMessage()).isEqualTo("Internal server error");
    }

    @Test
    @DisplayName("ErrorResponse includes path from WebRequest")
    void shouldIncludePathInErrorResponse() {
        when(webRequest.getDescription(false)).thenReturn("uri=/api/v1/test");

        ResponseEntity<ErrorResponse> response = handler.handleBusinessException(
                new BusinessException("msg", ErrorCodes.INVALID_INPUT), webRequest);

        assertThat(response.getBody().getPath()).isEqualTo("uri=/api/v1/test");
        assertThat(response.getBody().getTimestamp()).isNotNull();
    }
}
