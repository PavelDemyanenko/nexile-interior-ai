package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.infrastructure.storage.DownloadedImage;
import com.designgen.infrastructure.storage.ImageDownloadException;
import com.designgen.infrastructure.storage.ImageDownloader;
import com.designgen.infrastructure.storage.StorageService;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProductImageService unit tests")
class ProductImageServiceTest {

    @Mock
    private StorageService storageService;
    @Mock
    private ImageDownloader imageDownloader;

    @InjectMocks
    private ProductImageService productImageService;

    @Test
    @DisplayName("blank sourceUrl is returned unchanged without touching storage")
    void blankSourceUrlIsNoOp() {
        assertThat(productImageService.mirrorImage("sofa-001", null)).isNull();
        assertThat(productImageService.mirrorImage("sofa-001", "")).isEmpty();
        verify(storageService, never()).exists(anyString());
        verify(imageDownloader, never()).download(anyString());
    }

    @Test
    @DisplayName("an already-internal key is returned unchanged (repeat import safety)")
    void alreadyInternalKeyIsNoOp() {
        String result = productImageService.mirrorImage("sofa-001", "products/sofa-001.jpg");

        assertThat(result).isEqualTo("products/sofa-001.jpg");
        verify(storageService, never()).exists(anyString());
        verify(imageDownloader, never()).download(anyString());
    }

    @Test
    @DisplayName("already-cached image skips downloading again")
    void cachedImageSkipsDownload() {
        when(storageService.exists("products/sofa-001.jpg")).thenReturn(true);

        String result = productImageService.mirrorImage("sofa-001", "https://cdn.example.com/sofa.jpg");

        assertThat(result).isEqualTo("products/sofa-001.jpg");
        verify(imageDownloader, never()).download(anyString());
        verify(storageService, never()).upload(anyString(), any(byte[].class), anyString());
    }

    @Test
    @DisplayName("downloads, uploads with the sniffed content type, and returns the storage key")
    void downloadsAndUploadsOnFirstMirror() {
        when(storageService.exists("products/sofa-001.png")).thenReturn(false);
        byte[] bytes = {1, 2, 3};
        when(imageDownloader.download("https://cdn.example.com/sofa.png"))
                .thenReturn(new DownloadedImage(bytes, "image/png"));

        String result = productImageService.mirrorImage("sofa-001", "https://cdn.example.com/sofa.png");

        assertThat(result).isEqualTo("products/sofa-001.png");
        verify(storageService).upload(eq("products/sofa-001.png"), eq(bytes), eq("image/png"));
    }

    @Test
    @DisplayName("falls back to a guessed content type when the server doesn't report one")
    void fallsBackToGuessedContentTypeWhenMissing() {
        when(storageService.exists("products/sofa-001.jpg")).thenReturn(false);
        byte[] bytes = {1, 2, 3};
        when(imageDownloader.download("https://cdn.example.com/sofa.jpg"))
                .thenReturn(new DownloadedImage(bytes, null));

        productImageService.mirrorImage("sofa-001", "https://cdn.example.com/sofa.jpg");

        verify(storageService).upload(eq("products/sofa-001.jpg"), eq(bytes), eq("image/jpeg"));
    }

    @Test
    @DisplayName("an unrecognized URL extension defaults to .jpg")
    void unrecognizedExtensionDefaultsToJpg() {
        when(storageService.exists("products/sofa-001.jpg")).thenReturn(true);

        String result = productImageService.mirrorImage("sofa-001", "https://cdn.example.com/sofa-image");

        assertThat(result).isEqualTo("products/sofa-001.jpg");
    }

    @Test
    @DisplayName("a download failure falls back to the original external URL instead of losing the image")
    void downloadFailureFallsBackToOriginalUrl() {
        when(storageService.exists(anyString())).thenReturn(false);
        when(imageDownloader.download("https://cdn.example.com/sofa.jpg"))
                .thenThrow(new ImageDownloadException("timeout"));

        String result = productImageService.mirrorImage("sofa-001", "https://cdn.example.com/sofa.jpg");

        assertThat(result).isEqualTo("https://cdn.example.com/sofa.jpg");
        verify(storageService, never()).upload(anyString(), any(byte[].class), anyString());
    }
}
