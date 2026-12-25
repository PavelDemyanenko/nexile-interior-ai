package com.designgen.api.websocket;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.designgen.application.model.NotificationMessage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProgressWebSocketHandler extends TextWebSocketHandler {

    private final ObjectMapper objectMapper;
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String taskId = getTaskId(session);
        if (taskId != null) {
            sessions.put(taskId, session);
            log.info("WebSocket connected for task: {}", taskId);
        }
        super.afterConnectionEstablished(session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        log.debug("Received message: {}", message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        String taskId = getTaskId(session);
        if (taskId != null) {
            sessions.remove(taskId);
            log.info("WebSocket disconnected for task: {}", taskId);
        }
        super.afterConnectionClosed(session, status);
    }

    public void dispatchToSession(NotificationMessage notification) {
        String taskId = notification.taskId();
        WebSocketSession session = sessions.get(taskId);
        if (session != null && session.isOpen()) {
            try {
                String json = objectMapper.writeValueAsString(notification.toPayloadMap());
                synchronized (session) {
                    session.sendMessage(new TextMessage(json));
                }
                log.debug("Notification delivered to task: {}", taskId);
            } catch (Exception e) {
                log.error("Error delivering notification to task: {}", taskId, e);
            }
        }
    }

    public void dispatchToSessionError(Exception e) {
        log.error("Error deserializing Redis notification message", e);
    }

    private String getTaskId(WebSocketSession session) {
        if (session == null || session.getUri() == null) {
            return null;
        }
        String query = session.getUri().getQuery();
        if (query != null && query.contains("taskId=")) {
            String[] parts = query.split("taskId=");
            if (parts.length > 1) {
                return parts[1].split("&")[0];
            }
        }
        return null;
    }
}
