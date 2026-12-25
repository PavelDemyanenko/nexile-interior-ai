package com.designgen.infrastructure.storage;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.springframework.stereotype.Component;

/**
 * Downloads an arbitrary external image URL (e.g. a marketplace CDN link) with bounded
 * connect/request timeouts and a size cap - unlike the ad-hoc {@code URI.toURL().openStream()}
 * used elsewhere (see {@code GoogleGenAiGateway.downloadImage}), which has no timeout at all and
 * is unsafe to reuse for a batch of many sequential downloads (a single hung URL would stall the
 * whole caller).
 */
@Component
public class HttpImageDownloader implements ImageDownloader {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final long MAX_BYTES = 10L * 1024 * 1024;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    public DownloadedImage download(String url) {
        HttpResponse<byte[]> response;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .GET()
                    .build();
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new ImageDownloadException("Failed to download image from " + url, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ImageDownloadException("Interrupted while downloading image from " + url, e);
        }

        if (response.statusCode() != 200) {
            throw new ImageDownloadException("Unexpected status " + response.statusCode() + " for " + url);
        }
        byte[] body = response.body();
        if (body == null || body.length == 0) {
            throw new ImageDownloadException("Empty response body for " + url);
        }
        if (body.length > MAX_BYTES) {
            throw new ImageDownloadException("Image too large (" + body.length + " bytes) for " + url);
        }
        String contentType = response.headers().firstValue("Content-Type").orElse(null);
        return new DownloadedImage(body, contentType);
    }
}
