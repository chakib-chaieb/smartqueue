package com.smartqueue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Real-time updates arrive over WebSocket without the client polling. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebSocketTest {

    @LocalServerPort int port;
    @Autowired TestRestTemplate rest;
    @Autowired ObjectMapper json;

    @Test
    void clientReceivesQueueAndTicketEvents() throws Exception {
        String admin = token("/api/auth/login", "{\"email\":\"admin@test.local\",\"password\":\"AdminPass123\"}");
        long serviceId = json.readTree(post("/api/admin/services", admin,
                "{\"name\":\"WS " + UUID.randomUUID() + "\"}")).get("id").asLong();
        String client = token("/api/auth/register", "{\"fullName\":\"W\",\"email\":\"ws-" + UUID.randomUUID()
                + "@t.local\",\"password\":\"ClientPass123\"}");

        BlockingQueue<String> events = new LinkedBlockingQueue<>();
        WebSocketSession ws = new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession s, TextMessage m) {
                events.add(m.getPayload());
            }
        }, "ws://localhost:" + port + "/ws?token=" + client).get(5, TimeUnit.SECONDS);

        post("/api/tickets", client, "{\"serviceId\":" + serviceId + "}");
        JsonNode first = json.readTree(events.poll(5, TimeUnit.SECONDS));
        assertThat(first.get("type").asText()).isEqualTo("QUEUE_UPDATED");
        assertThat(first.get("serviceId").asLong()).isEqualTo(serviceId);
        ws.close();
    }

    @Test
    void invalidTokenIsRejected() throws Exception {
        BlockingQueue<CloseStatus> closed = new LinkedBlockingQueue<>();
        new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override
            public void afterConnectionClosed(WebSocketSession s, CloseStatus status) {
                closed.add(status);
            }
        }, "ws://localhost:" + port + "/ws?token=bogus").get(5, TimeUnit.SECONDS);
        CloseStatus status = closed.poll(5, TimeUnit.SECONDS);
        assertThat(status).isNotNull();
        assertThat(status.getCode()).isEqualTo(CloseStatus.POLICY_VIOLATION.getCode());
    }

    private String token(String path, String body) throws Exception {
        return json.readTree(post(path, null, body)).get("token").asText();
    }

    private String post(String path, String bearer, String body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (bearer != null) h.setBearerAuth(bearer);
        return rest.postForEntity(URI.create("http://localhost:" + port + path), new HttpEntity<>(body, h), String.class).getBody();
    }
}
