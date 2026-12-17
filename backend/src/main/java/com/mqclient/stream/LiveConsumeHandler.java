package com.mqclient.stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.adapter.MqSessionManager;
import com.mqclient.model.ConsumeRequest;
import com.mqclient.model.MqMessage;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LiveConsumeHandler extends TextWebSocketHandler {
    private final MqSessionManager sessionManager;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, AutoCloseable> activeConsumers = new ConcurrentHashMap<>();

    public LiveConsumeHandler(MqSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    @Override
    protected void handleTextMessage(WebSocketSession ws, TextMessage message) throws Exception {
        JsonNode root = mapper.readTree(message.getPayload());
        String action = root.path("action").asText("");
        if ("stop".equalsIgnoreCase(action)) {
            stopForWs(ws.getId());
            sendFrame(ws, Map.of("type", "status", "status", "stopped"));
            return;
        }
        if ("start".equalsIgnoreCase(action)) {
            stopForWs(ws.getId());
            String sessionId = root.path("sessionId").asText();
            ConsumeRequest req = mapper.treeToValue(root.path("request"), ConsumeRequest.class);
            MqSession mqSession = sessionManager.getSession(sessionId);
            MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);

            AutoCloseable handle = adapter.startLiveConsume(
                    mqSession,
                    req,
                    (MqMessage msg) -> sendFrame(ws, Map.of("type", "message", "data", msg)),
                    (Throwable err) -> sendFrame(ws, Map.of("type", "error", "message", err.getMessage() != null ? err.getMessage() : "消费异常"))
            );
            activeConsumers.put(ws.getId(), handle);
            sendFrame(ws, Map.of("type", "status", "status", "running"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession ws, CloseStatus status) {
        stopForWs(ws.getId());
    }

    private void stopForWs(String wsId) {
        AutoCloseable handle = activeConsumers.remove(wsId);
        if (handle != null) {
            try { handle.close(); } catch (Exception ignored) {}
        }
    }

    private void sendFrame(WebSocketSession ws, Object payload) {
        if (!ws.isOpen()) return;
        try {
            synchronized (ws) {
                if (ws.isOpen()) {
                    ws.sendMessage(new TextMessage(mapper.writeValueAsString(payload)));
                }
            }
        } catch (Exception ignored) {}
    }
}
