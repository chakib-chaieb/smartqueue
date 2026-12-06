package com.smartqueue.realtime;

import com.smartqueue.repo.UserRepository;
import com.smartqueue.security.JwtService;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Optional;

/** WebSocket endpoint /ws?token=<jwt>. Server-push only; incoming messages are ignored. */
@Component
public class QueueSocketHandler extends TextWebSocketHandler {

    private final JwtService jwt;
    private final UserRepository users;
    private final RealtimeHub hub;

    public QueueSocketHandler(JwtService jwt, UserRepository users, RealtimeHub hub) {
        this.jwt = jwt;
        this.users = users;
        this.hub = hub;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        String token = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams().getFirst("token");
        Optional<Long> uid = token == null ? Optional.empty()
                : jwt.parseUserId(token).filter(id -> users.findById(id).map(u -> u.isActive()).orElse(false));
        if (uid.isEmpty()) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("Invalid token"));
            return;
        }
        hub.register(uid.get(), session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        hub.unregister(session);
    }
}
