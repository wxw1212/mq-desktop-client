package com.mqclient.controller;

import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.adapter.MqSessionManager;
import com.mqclient.model.MqMessage;
import com.mqclient.model.PeekRequest;
import com.mqclient.model.PublishRequest;
import com.mqclient.model.SearchRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sessions/{sessionId}/messages")
public class MessageController {
    private final MqSessionManager sessionManager;

    public MessageController(MqSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    @PostMapping("/publish")
    public Map<String, String> publish(@PathVariable String sessionId, @RequestBody PublishRequest request) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        String msgId = adapter.publishMessage(session, request);
        return Map.of("messageId", msgId != null ? msgId : "OK");
    }

    @PostMapping("/peek")
    public List<MqMessage> peek(@PathVariable String sessionId, @RequestBody PeekRequest request) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        return adapter.peekMessages(session, request);
    }

    @PostMapping("/search")
    public List<MqMessage> search(@PathVariable String sessionId, @RequestBody SearchRequest request) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        return adapter.searchMessages(session, request);
    }
}
