package com.designgen.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import com.designgen.api.BaseIntegrationTest;
import com.designgen.infrastructure.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Upload Controller Integration Tests")
class UploadControllerIntegrationTest extends BaseIntegrationTest {

    private static final String TEST_USER_ID = "test-user-1";
    private static final String TEST_EMAIL = "test@example.com";
    private static final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private StorageService storageService;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        insertTestUser(TEST_USER_ID, TEST_EMAIL, "testuser", "USER");
    }

    private String body(org.springframework.test.web.servlet.assertj.MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private String extractImagePath(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            return node.get("imagePath").asText();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse imagePath from: " + json, e);
        }
    }

    @Nested
    @DisplayName("POST /api/v1/uploads")
    class UploadFile {

        @Test
        @DisplayName("UP-01: Upload valid JPEG → 200, response has imagePath + url")
        void shouldUploadJpegAndReturnImagePath() {
            byte[] imageBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, 5};
            MockMultipartFile file = new MockMultipartFile(
                    "file", "room.jpg", MediaType.IMAGE_JPEG_VALUE, imageBytes);

            var result = mockMvcTester.post()
                    .uri("/api/v1/uploads")
                    .multipart()
                    .file(file)
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains("\"imagePath\"");
            assertThat(responseBody).contains("\"url\"");
            assertThat(responseBody).contains("uploads/" + TEST_USER_ID + "/");
            assertThat(responseBody).contains(".jpg");
        }

        @Test
        @DisplayName("UP-02: Upload PNG → 200, imagePath has .png extension")
        void shouldUploadPngAndReturnCorrectExtension() {
            byte[] imageBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, (byte) 0x0D, (byte) 0x0A};
            MockMultipartFile file = new MockMultipartFile(
                    "file", "room.png", MediaType.IMAGE_PNG_VALUE, imageBytes);

            var result = mockMvcTester.post()
                    .uri("/api/v1/uploads")
                    .multipart()
                    .file(file)
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains(".png");
        }

        @Test
        @DisplayName("UP-03: Upload with explicit contentType param → 200, uses provided contentType")
        void shouldUseExplicitContentTypeParam() {
            byte[] imageBytes = new byte[]{1, 2, 3, 4, 5, 6, 7, 8};
            MockMultipartFile file = new MockMultipartFile(
                    "file", "room.bin", MediaType.APPLICATION_OCTET_STREAM_VALUE, imageBytes);

            var result = mockMvcTester.post()
                    .uri("/api/v1/uploads")
                    .multipart()
                    .file(file)
                    .param("contentType", "image/webp")
                    .exchange();

            assertThat(result).hasStatusOk();
            String responseBody = body(result);
            assertThat(responseBody).contains(".webp");
        }

        @Test
        @DisplayName("UP-04: Upload without file → error")
        void shouldRejectRequestWithoutFile() {
            mockMvcTester.post()
                    .uri("/api/v1/uploads")
                    .multipart()
                    .assertThat()
                    .hasStatus5xxServerError();
        }

        @Test
        @DisplayName("UP-05: Upload empty file → 4xx")
        void shouldRejectEmptyFile() {
            MockMultipartFile file = new MockMultipartFile(
                    "file", "empty.jpg", MediaType.IMAGE_JPEG_VALUE, new byte[0]);

            mockMvcTester.post()
                    .uri("/api/v1/uploads")
                    .multipart()
                    .file(file)
                    .assertThat()
                    .hasStatus4xxClientError();
        }
    }

    @Nested
    @DisplayName("S3 storage verification")
    class S3StorageVerification {

        @Test
        @DisplayName("UP-06: Uploaded JPEG is actually stored in S3 (LocalStack)")
        void shouldStoreFileInS3() {
            byte[] imageBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, 5};
            MockMultipartFile file = new MockMultipartFile(
                    "file", "room.jpg", MediaType.IMAGE_JPEG_VALUE, imageBytes);

            var result = mockMvcTester.post()
                    .uri("/api/v1/uploads")
                    .multipart()
                    .file(file)
                    .exchange();

            assertThat(result).hasStatusOk();
            String imagePath = extractImagePath(body(result));

            assertThat(storageService.exists(imagePath))
                    .as("File must exist in S3 at path: %s", imagePath)
                    .isTrue();
        }

        @Test
        @DisplayName("UP-07: Downloaded bytes from S3 match uploaded bytes")
        void shouldDownloadSameBytesFromS3() {
            byte[] imageBytes = new byte[]{10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
            MockMultipartFile file = new MockMultipartFile(
                    "file", "room.jpg", MediaType.IMAGE_JPEG_VALUE, imageBytes);

            var result = mockMvcTester.post()
                    .uri("/api/v1/uploads")
                    .multipart()
                    .file(file)
                    .exchange();

            assertThat(result).hasStatusOk();
            String imagePath = extractImagePath(body(result));

            byte[] downloaded = storageService.download(imagePath);
            assertThat(downloaded)
                    .as("Downloaded bytes must match uploaded bytes")
                    .containsExactly(imageBytes);
        }

        @Test
        @DisplayName("UP-08: Multiple uploads create distinct S3 keys (UUID uniqueness)")
        void shouldCreateDistinctKeysForMultipleUploads() {
            byte[] bytes1 = new byte[]{1, 2, 3};
            byte[] bytes2 = new byte[]{4, 5, 6};
            MockMultipartFile file1 = new MockMultipartFile(
                    "file", "a.jpg", MediaType.IMAGE_JPEG_VALUE, bytes1);
            MockMultipartFile file2 = new MockMultipartFile(
                    "file", "b.jpg", MediaType.IMAGE_JPEG_VALUE, bytes2);

            var result1 = mockMvcTester.post()
                    .uri("/api/v1/uploads")
                    .multipart()
                    .file(file1)
                    .exchange();

            var result2 = mockMvcTester.post()
                    .uri("/api/v1/uploads")
                    .multipart()
                    .file(file2)
                    .exchange();

            assertThat(result1).hasStatusOk();
            assertThat(result2).hasStatusOk();

            String path1 = extractImagePath(body(result1));
            String path2 = extractImagePath(body(result2));

            assertThat(path1).isNotEqualTo(path2);
            assertThat(storageService.exists(path1)).isTrue();
            assertThat(storageService.exists(path2)).isTrue();
            assertThat(storageService.download(path1)).containsExactly(bytes1);
            assertThat(storageService.download(path2)).containsExactly(bytes2);
        }
    }
}
