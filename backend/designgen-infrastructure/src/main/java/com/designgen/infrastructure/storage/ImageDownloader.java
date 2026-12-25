package com.designgen.infrastructure.storage;

public interface ImageDownloader {

    /**
     * Downloads bytes from an external image URL.
     *
     * @throws ImageDownloadException on any failure - non-200 status, timeout, network error, or
     *                                the response exceeding the size cap.
     */
    DownloadedImage download(String url);
}
