package com.designgen.api.security;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.designgen.api.BaseIntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Auth Service Integration Tests")
class AuthServiceIntegrationTest extends BaseIntegrationTest {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        cleanDatabase();
        jdbcTemplate.execute("DELETE FROM designgen.order_item");
        jdbcTemplate.execute("DELETE FROM designgen.customer_order");
    }

    private String extractField(String body, String field) {
        try {
            return objectMapper.readTree(body).path(field).asText();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private String body(org.springframework.test.web.servlet.assertj.MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private String registerUser(String email, String username, String password) {
        String json = """
                {
                    "email": "%s",
                    "username": "%s",
                    "password": "%s",
                    "firstName": "Test",
                    "lastName": "User"
                }""".formatted(email, username, password);

        var result = mockMvcTester.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();

        assertThat(result).hasStatus2xxSuccessful();
        return extractField(body(result), "userId");
    }

    @Nested
    @DisplayName("Register")
    class Register {

        @Test
        @DisplayName("AUTH-01: Register new user → 200 + tokens + userId")
        void shouldRegisterNewUser() {
            String userId = registerUser("newuser@test.com", "newuser", "Password123!");

            assertThat(userId).isNotBlank();

            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM designgen.app_user WHERE user_id = ?",
                    Integer.class, userId);
            assertThat(count).isEqualTo(1);

            String role = jdbcTemplate.queryForObject(
                    "SELECT role FROM designgen.user_roles WHERE user_id = ?",
                    String.class, userId);
            assertThat(role).isEqualTo("USER");
        }

        @Test
        @DisplayName("AUTH-02: Register duplicate email → 4xx")
        void shouldRejectDuplicateEmail() {
            registerUser("dup@test.com", "user1", "Password123!");

            String json = """
                    {
                        "email": "dup@test.com",
                        "username": "user2",
                        "password": "Password123!",
                        "firstName": "Test",
                        "lastName": "User"
                    }""";

            mockMvcTester.post()
                    .uri("/api/v1/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .assertThat().hasStatus4xxClientError();
        }

        @Test
        @DisplayName("AUTH-03: Register with invalid input → 4xx")
        void shouldRejectInvalidInput() {
            String json = """
                    {"email": "not-an-email", "username": "", "password": ""}""";

            mockMvcTester.post()
                    .uri("/api/v1/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .assertThat().hasStatus4xxClientError();
        }
    }

    @Nested
    @DisplayName("Login")
    class Login {

        @Test
        @DisplayName("AUTH-04: Login with valid credentials → 200 + tokens")
        void shouldLoginWithValidCredentials() {
            registerUser("login@test.com", "loginuser", "Password123!");

            String json = """
                    {"email": "login@test.com", "password": "Password123!"}""";

            var result = mockMvcTester.post()
                    .uri("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .exchange();

            assertThat(result).hasStatus2xxSuccessful();
            String responseBody = body(result);
            assertThat(extractField(responseBody, "accessToken")).isNotBlank();
            assertThat(extractField(responseBody, "refreshToken")).isNotBlank();
        }

        @Test
        @DisplayName("AUTH-05: Login with wrong password → 4xx")
        void shouldRejectWrongPassword() {
            registerUser("wrong@test.com", "wronguser", "Password123!");

            String json = """
                    {"email": "wrong@test.com", "password": "WrongPassword!"}""";

            mockMvcTester.post()
                    .uri("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .assertThat().hasStatus4xxClientError();
        }

        @Test
        @DisplayName("AUTH-06: Login with non-existent email → 4xx")
        void shouldRejectNonExistentEmail() {
            String json = """
                    {"email": "nonexistent@test.com", "password": "Password123!"}""";

            mockMvcTester.post()
                    .uri("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .assertThat().hasStatus4xxClientError();
        }
    }

    @Nested
    @DisplayName("Refresh")
    class Refresh {

        @Test
        @DisplayName("AUTH-07: Refresh token → new token pair")
        void shouldRefreshToken() {
            registerUser("refresh@test.com", "refreshuser", "Password123!");

            String loginJson = """
                    {"email": "refresh@test.com", "password": "Password123!"}""";

            var loginResult = mockMvcTester.post()
                    .uri("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginJson)
                    .exchange();

            assertThat(loginResult).hasStatus2xxSuccessful();
            String refreshToken = extractField(
                    body(loginResult), "refreshToken");
            assertThat(refreshToken).isNotBlank();

            String refreshJson = """
                    {"refreshToken": "%s"}""".formatted(refreshToken);

            var result = mockMvcTester.post()
                    .uri("/api/v1/auth/refresh")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(refreshJson)
                    .exchange();

            assertThat(result).hasStatus2xxSuccessful();
            String newAccessToken = extractField(
                    body(result), "accessToken");
            assertThat(newAccessToken).isNotBlank();
        }
    }

    @Nested
    @DisplayName("Guest Login")
    class GuestLogin {

        @Test
        @DisplayName("AUTH-08: Guest login → 200 + guest tokens")
        void shouldLoginAsGuest() {
            var result = mockMvcTester.post()
                    .uri("/api/v1/auth/guest")
                    .exchange();

            assertThat(result).hasStatus2xxSuccessful();
            String responseBody = body(result);
            assertThat(extractField(responseBody, "userId")).startsWith("guest-");
            assertThat(extractField(responseBody, "accessToken")).isNotBlank();
            assertThat(extractField(responseBody, "refreshToken")).isNotBlank();
            assertThat(responseBody).contains("GUEST");
        }

        @Test
        @DisplayName("AUTH-08b: Multiple guest logins → different userIds")
        void shouldCreateDifferentGuestUsers() {
            var result1 = mockMvcTester.post()
                    .uri("/api/v1/auth/guest")
                    .exchange();
            var result2 = mockMvcTester.post()
                    .uri("/api/v1/auth/guest")
                    .exchange();

            String userId1 = extractField(body(result1), "userId");
            String userId2 = extractField(body(result2), "userId");
            assertThat(userId1).startsWith("guest-");
            assertThat(userId2).startsWith("guest-");
            assertThat(userId1).isNotEqualTo(userId2);
        }

        @Test
        @DisplayName("AUTH-08c: Guest tokens are usable (refresh → new pair)")
        void shouldRefreshGuestToken() {
            var guestResult = mockMvcTester.post()
                    .uri("/api/v1/auth/guest")
                    .exchange();
            assertThat(guestResult).hasStatus2xxSuccessful();

            String refreshToken = extractField(body(guestResult), "refreshToken");
            assertThat(refreshToken).isNotBlank();

            String refreshJson = """
                    {"refreshToken": "%s"}""".formatted(refreshToken);

            var refreshResult = mockMvcTester.post()
                    .uri("/api/v1/auth/refresh")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(refreshJson)
                    .exchange();

            // Guests have no app_user row, so refresh used to fail with USER_NOT_FOUND and the
            // session died with the first access token. It must now hand out a fresh GUEST pair.
            assertThat(refreshResult).hasStatus2xxSuccessful();
            String refreshBody = body(refreshResult);
            assertThat(extractField(refreshBody, "accessToken")).isNotBlank();
            assertThat(extractField(refreshBody, "refreshToken")).isNotBlank().isNotEqualTo(refreshToken);
            assertThat(refreshBody).contains("GUEST");
        }
    }

    @Nested
    @DisplayName("Password Reset")
    class PasswordReset {

        @Test
        @DisplayName("AUTH-09: Request password reset for existing email → 200")
        void shouldAcceptPasswordResetForExistingEmail() {
            registerUser("reset@test.com", "resetuser", "Password123!");

            String json = """
                    {"email": "reset@test.com"}""";

            mockMvcTester.post()
                    .uri("/api/v1/auth/password-reset")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .assertThat().hasStatus2xxSuccessful();
        }

        @Test
        @DisplayName("AUTH-10: Request password reset for unknown email → same 200 (anti-enumeration)")
        void shouldReturnSameResponseForUnknownEmail() {
            String json = """
                    {"email": "nonexistent@test.com"}""";

            mockMvcTester.post()
                    .uri("/api/v1/auth/password-reset")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .assertThat().hasStatus2xxSuccessful();
        }

        @Test
        @DisplayName("AUTH-11: Confirm password reset with invalid token → 4xx")
        void shouldRejectPasswordResetWithInvalidToken() {
            String json = """
                    {"resetToken": "invalid-token", "newPassword": "NewPassword123!"}""";

            mockMvcTester.post()
                    .uri("/api/v1/auth/password-reset/confirm")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .assertThat().hasStatus4xxClientError();
        }
    }

    @Nested
    @DisplayName("Logout")
    class Logout {

        @Test
        @DisplayName("AUTH-12: Logout → 200")
        void shouldLogout() {
            String json = """
                    {"refreshToken": "mock-refresh-123"}""";

            mockMvcTester.post()
                    .uri("/api/v1/auth/logout")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .assertThat().hasStatus2xxSuccessful();
        }

        @Test
        @DisplayName("AUTH-13: Logout all → 200")
        void shouldLogoutAll() {
            mockMvcTester.post()
                    .uri("/api/v1/auth/logout-all")
                    .assertThat().hasStatus2xxSuccessful();
        }
    }

    @Nested
    @DisplayName("Delete account")
    class DeleteAccount {

        @BeforeEach
        void seedTestUser() {
            insertTestUser("test-user-1", "deleteme@designgen.local", "deleteme");
        }

        @Test
        @DisplayName("AUTH-14: Delete account → 200, deactivates and marks deletion_requested_at")
        void shouldRequestDeletion() {
            mockMvcTester.delete()
                    .uri("/api/v1/users/me")
                    .assertThat().hasStatus2xxSuccessful();

            var row = jdbcTemplate.queryForMap(
                    "SELECT active, deletion_requested_at FROM designgen.app_user WHERE user_id = ?",
                    "test-user-1");
            assertThat(row.get("active")).isEqualTo(false);
            assertThat(row.get("deletion_requested_at")).isNotNull();
        }

        @Test
        @DisplayName("AUTH-15: Delete account is idempotent - a second call stays 200 and keeps the original timestamp")
        void shouldBeIdempotent() {
            mockMvcTester.delete().uri("/api/v1/users/me").assertThat().hasStatus2xxSuccessful();
            var first = jdbcTemplate.queryForObject(
                    "SELECT deletion_requested_at FROM designgen.app_user WHERE user_id = ?",
                    java.sql.Timestamp.class, "test-user-1");

            mockMvcTester.delete().uri("/api/v1/users/me").assertThat().hasStatus2xxSuccessful();
            var second = jdbcTemplate.queryForObject(
                    "SELECT deletion_requested_at FROM designgen.app_user WHERE user_id = ?",
                    java.sql.Timestamp.class, "test-user-1");

            assertThat(second).isEqualTo(first);
        }

        @Test
        @DisplayName("AUTH-16: A deactivated account can no longer log in")
        void deactivatedAccountCannotLogIn() {
            mockMvcTester.delete().uri("/api/v1/users/me").assertThat().hasStatus2xxSuccessful();

            String json = """
                    {"email": "deleteme@designgen.local", "password": "irrelevant"}""";
            mockMvcTester.post()
                    .uri("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
                    .assertThat().hasStatus4xxClientError();
        }
    }
}
