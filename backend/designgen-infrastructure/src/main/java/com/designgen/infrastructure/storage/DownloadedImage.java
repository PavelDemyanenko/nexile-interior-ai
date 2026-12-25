package com.designgen.infrastructure.storage;

/** Result of {@link ImageDownloader#download(String)} - raw bytes plus the server-reported content type. */
public record DownloadedImage(byte[] bytes, String contentType) {
}
