package com.designgen.api.websocket;

import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class JwtHandshakeInterceptor implements HandshakeInterceptor {

    private final ObjectProvider<JwtDecoder> jwtDecoderProvider;

    public JwtHandshakeInterceptor(ObjectProvider<JwtDecoder> jwtDecoderProvider) {
        this.jwtDecoderProvider = jwtDecoderProvider;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        JwtDecoder decoder = jwtDecoderProvider.getIfAvailable();
        if (decoder == null) {
            log.debug("WebSocket handshake allowed: security disabled (no JwtDecoder)");
            attributes.put("userId", "anonymous");
            return true;
        }
        String token = extractToken(request);
        if (token == null) {
            log.warn("WebSocket handshake rejected: no token");
            return false;
        }
        try {
            Jwt jwt = decoder.decode(token);
            attributes.put("userId", jwt.getSubject());
            attributes.put("email", jwt.getClaimAsString("email"));
            log.debug("WebSocket handshake authorized: userId={}", jwt.getSubject());
            return true;
        } catch (Exception e) {
            log.warn("WebSocket handshake rejected: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception) {
    }

    private String extractToken(ServerHttpRequest request) {
        String query = request.getURI().getQuery();
        if (query != null && query.contains("token=")) {
            String[] parts = query.split("token=");
            if (parts.length > 1) {
                return parts[1].split("&")[0];
            }
        }
        String auth = request.getHeaders().getFirst("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7);
        }
        return null;
    }
}
