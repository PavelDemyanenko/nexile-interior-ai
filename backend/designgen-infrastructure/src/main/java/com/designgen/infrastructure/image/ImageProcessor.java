package com.designgen.infrastructure.image;

public interface ImageProcessor {

    byte[] upscale(byte[] image, String targetResolution);

    byte[] crop(byte[] image, int width, int height);

    byte[] enhance(byte[] image);
}
