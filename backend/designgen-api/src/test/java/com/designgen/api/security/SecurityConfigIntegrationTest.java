package com.designgen.api.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import com.designgen.api.BaseIntegrationTest;

@TestPropertySource(properties = "security.enabled=true")
public class SecurityConfigIntegrationTest extends BaseIntegrationTest {

  @Test
  public void testPublicEndpointAccess() {
    mockMvcTester.get().uri("/api/v1/presets").assertThat().hasStatusOk();
  }

  @Test
  public void testProtectedEndpointRequiresAuth() {
    mockMvcTester
        .post()
        .uri("/api/v1/design/generate")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"imagePath\": \"/test.jpg\"}")
        .assertThat()
        .hasStatus4xxClientError();
  }

  // ---- anonymous guest sessions are a storefront only ----

  private String guestToken() throws Exception {
    var result = mockMvcTester.post().uri("/api/v1/auth/guest").exchange();
    return field(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8), "accessToken");
  }

  private String userToken() throws Exception {
    String email = "sec-" + java.util.UUID.randomUUID() + "@example.com";
    var result = mockMvcTester.post().uri("/api/v1/auth/register")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + email + "\",\"username\":\"secuser\",\"password\":\"Passw0rd!123\"}")
        .exchange();
    return field(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8), "accessToken");
  }

  private static String field(String json, String name) {
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
    if (!m.find()) {
      throw new AssertionError("no " + name + " in " + json);
    }
    return m.group(1);
  }

  @Test
  public void guestCannotUploadGenerateOrderOrPay() throws Exception {
    String bearer = "Bearer " + guestToken();
    for (String path : new String[] {
        "/api/v1/uploads", "/api/v1/design/generate", "/api/v1/design/generate-manual",
        "/api/v1/design/generate-free-manual", "/api/v1/products/send-list", "/api/v1/billing/purchases"}) {
      mockMvcTester.post().uri(path).header("Authorization", bearer)
          .contentType(MediaType.APPLICATION_JSON).content("{}")
          .assertThat().hasStatus(org.springframework.http.HttpStatus.FORBIDDEN);
    }
    mockMvcTester.get().uri("/api/v1/orders").header("Authorization", bearer)
        .assertThat().hasStatus(org.springframework.http.HttpStatus.FORBIDDEN);
  }

  @Test
  public void guestCanStillBrowse() throws Exception {
    String bearer = "Bearer " + guestToken();
    mockMvcTester.get().uri("/api/v1/presets").header("Authorization", bearer).assertThat().hasStatusOk();
    mockMvcTester.get().uri("/api/v1/design/pricing").header("Authorization", bearer).assertThat().hasStatusOk();
  }

  @Test
  public void registeredUserIsNotBlockedByTheGuestRule() throws Exception {
    String bearer = "Bearer " + userToken();
    // Reaches the controller (validation error), i.e. it is not refused with 403 like a guest.
    mockMvcTester.post().uri("/api/v1/design/generate").header("Authorization", bearer)
        .contentType(MediaType.APPLICATION_JSON).content("{}")
        .assertThat().hasStatus(org.springframework.http.HttpStatus.BAD_REQUEST);
  }

  @Test
  public void actuatorInternalsAreNotForOrdinaryUsers() throws Exception {
    String bearer = "Bearer " + userToken();
    mockMvcTester.get().uri("/actuator/env").header("Authorization", bearer)
        .assertThat().hasStatus(org.springframework.http.HttpStatus.FORBIDDEN);
    mockMvcTester.get().uri("/actuator/health").assertThat().hasStatusOk();
  }
}
