package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.infrastructure.storage.StorageService;

@ExtendWith(MockitoExtension.class)
@DisplayName("ThumbnailService.ensureThumb")
class ThumbnailServiceTest {

  @Mock private StorageService storageService;
  @InjectMocks private ThumbnailService service;

  private static byte[] png(int w, int h) throws Exception {
    BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(img, "png", out);
    return out.toByteArray();
  }

  @Test
  @DisplayName("builds and stores a .thumb.jpg when none exists and returns its key")
  void createsWhenMissing() throws Exception {
    String path = "generated/u/2026/a.png";
    when(storageService.exists(path + ".thumb.jpg")).thenReturn(false);
    when(storageService.download(path)).thenReturn(png(1200, 900));

    String key = service.ensureThumb(path);

    assertThat(key).isEqualTo(path + ".thumb.jpg");
    ArgumentCaptor<byte[]> bytes = ArgumentCaptor.forClass(byte[].class);
    verify(storageService).upload(eq(key), bytes.capture(), eq("image/jpeg"));
    BufferedImage thumb = ImageIO.read(new java.io.ByteArrayInputStream(bytes.getValue()));
    assertThat(thumb.getWidth()).isEqualTo(360);
    assertThat(thumb.getHeight()).isEqualTo(270);
  }

  @Test
  @DisplayName("already-cached thumbnail is returned without touching the source")
  void reusesExisting() {
    String path = "generated/u/2026/a.png";
    when(storageService.exists(path + ".thumb.jpg")).thenReturn(true);

    assertThat(service.ensureThumb(path)).isEqualTo(path + ".thumb.jpg");
    verify(storageService, never()).download(any());
    verify(storageService, never()).upload(any(), any(byte[].class), any());
  }

  @Test
  @DisplayName("blank source or a storage failure yields null so the caller falls back to the full image")
  void failsSafe() {
    assertThat(service.ensureThumb(null)).isNull();
    assertThat(service.ensureThumb("  ")).isNull();

    String path = "generated/u/2026/a.png";
    when(storageService.exists(path + ".thumb.jpg")).thenReturn(false);
    when(storageService.download(path)).thenThrow(new RuntimeException("boom"));
    assertThat(service.ensureThumb(path)).isNull();
  }
}
