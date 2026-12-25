package com.designgen.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.annotation.Tool;

/**
 * The reasoning model must send provider.require_parameters and no response_format (Google rejects it with tools), also when the
 * options are derived the way ReActNode does it (default options + per-call tool callbacks). Checked on the wire
 * against a local HTTP server, because Spring AI silently drops options it does not understand.
 */
@DisplayName("OpenRouter reasoning model request shape")
class OpenRouterStructuredOutputTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private HttpServer server;
    private final AtomicReference<JsonNode> lastRequest = new AtomicReference<>();

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            lastRequest.set(JSON.readTree(exchange.getRequestBody().readAllBytes()));
            byte[] body = ("{\"id\":\"gen-1\",\"object\":\"chat.completion\",\"created\":1,\"model\":\"m\","
                    + "\"choices\":[{\"index\":0,\"finish_reason\":\"stop\",\"message\":{\"role\":\"assistant\","
                    + "\"content\":\"{}\"}}]}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    static class Tools {
        @Tool(description = "returns a path")
        public String generateImage(String prompt) {
            return "generated/x.png";
        }
    }

    @Test
    @DisplayName("request carries the tools of the call and require_parameters, but NO response_format")
    void requestShape() {
        OpenRouterModelConfig config = new OpenRouterModelConfig();
        ChatModel model = config.reasoningChatModel(ToolCallingManager.builder().build(), "test-key",
                "http://127.0.0.1:" + server.getAddress().getPort(), "google/gemini-2.5-flash", 0.7);

        // exactly what ReActNode does per iteration
        ToolCallingChatOptions.Builder<?> builder = ((ToolCallingChatOptions) model.getDefaultOptions()).mutate();
        ToolCallingChatOptions options = builder
                .toolCallbacks(List.of(ToolCallbacks.from(new Tools()))).build();
        model.call(new Prompt(List.of(new UserMessage("hi")), options));

        JsonNode req = lastRequest.get();
        assertThat(req).isNotNull();
        assertThat(req.path("model").asText()).isEqualTo("google/gemini-2.5-flash");
        // Google AI Studio answers 400 "Function calling with a response mime type: 'application/json' is
        // unsupported" to tools + a JSON response format, so none may be sent together with the tools.
        assertThat(req.has("response_format")).isFalse();
        assertThat(req.path("provider").path("require_parameters").asBoolean()).isTrue();
        assertThat(req.path("tools")).hasSize(1);
    }
}
