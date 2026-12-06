package com.smartqueue.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps connected WebSocket sessions and pushes events to them (after the DB transaction commits). */
@Component
public class RealtimeHub {

    private record Client(Long userId, WebSocketSession session) {
    }

    private final Map<String, Client> clients = new ConcurrentHashMap<>();
    private final ObjectMapper mapper;

    public RealtimeHub(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    void register(Long userId, WebSocketSession s) {
        clients.put(s.getId(), new Client(userId, new ConcurrentWebSocketSessionDecorator(s, 5000, 64 * 1024)));
    }

    void unregister(WebSocketSession s) {
        clients.remove(s.getId());
    }

    public int connectedCount() {
        return clients.size();
    }

    /** Public queue change (no personal data): every client refreshes its view. */
    public void queueChanged(Long serviceId) {
        afterCommit(() -> send(null, Map.of("type", "QUEUE_UPDATED", "serviceId", serviceId)));
    }

    /** Private event: only the owner of the ticket receives it. */
    public void ticketChanged(Long userId, Long ticketId, String status, String message) {
        afterCommit(() -> send(userId, Map.of("type", "TICKET_UPDATED", "ticketId", ticketId,
                "status", status, "message", message == null ? "" : message)));
    }

    private void afterCommit(Runnable r) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    r.run();
                }
            });
        } else {
            r.run();
        }
    }

    private void send(Long onlyUserId, Object payload) {
        String json;
        try {
            json = mapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            return;
        }
        for (Client c : clients.values()) {
            if (onlyUserId != null && !onlyUserId.equals(c.userId())) continue;
            try {
                if (c.session().isOpen()) c.session().sendMessage(new TextMessage(json));
            } catch (IOException | RuntimeException e) {
                try {
                    c.session().close(CloseStatus.SERVER_ERROR);
                } catch (IOException ignored) {
                    // already broken
                }
                clients.remove(c.session().getId());
            }
        }
    }
}
