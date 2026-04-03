package com.fraudflux.audit.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * WebSocket handler that broadcasts transaction updates to all connected clients.
 * Enables real-time push updates from audit service to Angular frontend.
 */
@Component
public class TransactionWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(TransactionWebSocketHandler.class);
    private final CopyOnWriteArraySet<WebSocketSession> sessions = new CopyOnWriteArraySet<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
        log.info("WebSocket connected: {} (total: {})", session.getId(), sessions.size());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
        log.info("WebSocket disconnected: {} (total: {})", session.getId(), sessions.size());
    }

    /**
     * Broadcast a message to all connected WebSocket clients.
     *
     * Four Kafka listener threads push updates concurrently, and a
     * {@link WebSocketSession} does not tolerate concurrent sends — so each
     * session is written to under its own monitor.
     */
    public void broadcast(String message) {
        TextMessage payload = new TextMessage(message);
        for (WebSocketSession session : sessions) {
            if (!session.isOpen()) {
                continue;
            }
            try {
                synchronized (session) {
                    session.sendMessage(payload);
                }
            } catch (IOException e) {
                log.error("Failed to send WebSocket message to {}: {}",
                        session.getId(), e.getMessage());
                sessions.remove(session);
            }
        }
    }
}
