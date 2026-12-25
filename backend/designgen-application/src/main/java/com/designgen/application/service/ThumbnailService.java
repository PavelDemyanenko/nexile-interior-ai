package com.designgen.application.service;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import org.springframework.stereotype.Service;

import com.designgen.infrastructure.storage.StorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Generates small JPEG previews of stored images so admin list views do not pull full-size originals for every
 * thumbnail. A thumbnail is stored next to the original under a fixed suffix ({@link #SUFFIX}) and is created lazily
 * on first request, then served as an ordinary static object. Failure to build one is never fatal: the caller falls
 * back to the full image.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ThumbnailService {

  static final String SUFFIX = ".thumb.jpg";
  private static final int MAX_WIDTH = 360;
  private static final float QUALITY = 0.72f;

  private final StorageService storageService;

  /** Object key of the thumbnail that would represent {@code originalPath}. */
  public static String thumbKey(String originalPath) {
    return originalPath + SUFFIX;
  }

  /**
   * Ensure a thumbnail exists for {@code originalPath} and return its object key, or {@code null} when there is no
   * usable source or thumbnailing failed (caller should fall back to the full image). No-op when the key is blank or
   * the thumbnail is already stored.
   */
  public String ensureThumb(String originalPath) {
    if (originalPath == null || originalPath.isBlank()) {
      return null;
    }
    String key = thumbKey(originalPath);
    try {
      if (storageService.exists(key)) {
        return key;
      }
      byte[] thumb = resize(storageService.download(originalPath));
      if (thumb == null || thumb.length == 0) {
        return null;
      }
      storageService.upload(key, thumb, "image/jpeg");
      return key;
    } catch (Exception e) {
      log.warn("Could not build a thumbnail for {}: {}", originalPath, e.getMessage());
      return null;
    }
  }

  /** Downscale to at most {@link #MAX_WIDTH}px wide (never upscaling) and re-encode as a quality-JPEG. */
  private static byte[] resize(byte[] source) throws IOException {
    BufferedImage img = ImageIO.read(new ByteArrayInputStream(source));
    if (img == null) {
      return null;
    }
    int ow = img.getWidth();
    int oh = img.getHeight();
    int tw = Math.min(ow, MAX_WIDTH);
    int th = Math.max(1, Math.round((float) oh * tw / ow));

    // TYPE_INT_RGB flattens any alpha (PNG sources) onto black, which is fine for opaque design renders.
    BufferedImage out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = out.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(img, 0, 0, tw, th, null);
    } finally {
      g.dispose();
    }
    return encodeJpeg(out);
  }

  private static byte[] encodeJpeg(BufferedImage image) throws IOException {
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
    ImageWriteParam params = writer.getDefaultWriteParam();
    params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
    params.setCompressionQuality(QUALITY);
    ByteArrayOutputStream baos = new ByteArrayOutputStream();
    try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
      writer.setOutput(ios);
      writer.write(null, new IIOImage(image, null, null), params);
    } finally {
      writer.dispose();
    }
    return baos.toByteArray();
  }
}
