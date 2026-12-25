package com.designgen.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

class HttpImageDownloaderTest {

    private HttpServer server;
    private HttpImageDownloader downloader;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        downloader = new HttpImageDownloader();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private void serve(String path, int status, byte[] body, String contentType) {
        server.createContext(path, exchange -> {
            if (contentType != null) {
                exchange.getResponseHeaders().add("Content-Type", contentType);
            }
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
    }

    @Test
    void downloadsBytesAndReportsContentType() {
        byte[] body = {1, 2, 3, 4};
        serve("/image.jpg", 200, body, "image/jpeg");

        DownloadedImage result = downloader.download(baseUrl + "/image.jpg");

        assertThat(result.bytes()).isEqualTo(body);
        assertThat(result.contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void nonOkStatusThrows() {
        serve("/missing.jpg", 404, new byte[0], null);

        assertThatThrownBy(() -> downloader.download(baseUrl + "/missing.jpg"))
                .isInstanceOf(ImageDownloadException.class)
                .hasMessageContaining("404");
    }

    @Test
    void emptyBodyThrows() {
        serve("/empty.jpg", 200, new byte[0], "image/jpeg");

        assertThatThrownBy(() -> downloader.download(baseUrl + "/empty.jpg"))
                .isInstanceOf(ImageDownloadException.class)
                .hasMessageContaining("Empty");
    }

    @Test
    void oversizedBodyThrows() {
        byte[] tooBig = new byte[11 * 1024 * 1024];
        serve("/huge.jpg", 200, tooBig, "image/jpeg");

        assertThatThrownBy(() -> downloader.download(baseUrl + "/huge.jpg"))
                .isInstanceOf(ImageDownloadException.class)
                .hasMessageContaining("too large");
    }

    @Test
    void unreachableHostThrowsImageDownloadException() {
        server.stop(0);

        assertThatThrownBy(() -> downloader.download(baseUrl + "/anything.jpg"))
                .isInstanceOf(ImageDownloadException.class);
    }
}
