package com.mqclient.controller;

import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.adapter.MqSessionManager;
import com.mqclient.model.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sessions/{sessionId}/ops")
public class OpsController {
    private final MqSessionManager sessionManager;

    public OpsController(MqSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    @PostMapping("/resources")
    public Map<String, String> createResource(@PathVariable String sessionId, @RequestBody CreateResourceRequest request) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        adapter.createResource(session, request);
        return Map.of("status", "created");
    }

    @DeleteMapping("/resources")
    public Map<String, String> deleteResource(
            @PathVariable String sessionId,
            @RequestParam(required = false) String resourceType,
            @RequestParam String name) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        adapter.deleteResource(session, resourceType, name);
        return Map.of("status", "deleted");
    }

    @PostMapping("/purge")
    public Map<String, String> purgeResource(
            @PathVariable String sessionId,
            @RequestParam(required = false) String resourceType,
            @RequestParam String name) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        adapter.purgeResource(session, resourceType, name);
        return Map.of("status", "purged");
    }

    @PostMapping("/bindings")
    public Map<String, String> manageBinding(@PathVariable String sessionId, @RequestBody BindingRequest request) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        adapter.manageBinding(session, request);
        return Map.of("status", "ok");
    }

    @PostMapping("/reset-offset")
    public Map<String, String> resetOffset(@PathVariable String sessionId, @RequestBody ResetOffsetRequest request) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        adapter.resetOffset(session, request);
        return Map.of("status", "reset");
    }

    @PostMapping("/dlq/list")
    public List<MqMessage> listDlq(@PathVariable String sessionId, @RequestBody DlqListRequest request) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        return adapter.listDlqMessages(session, request);
    }

    @PostMapping("/dlq/resend")
    public Map<String, String> resendDlq(@PathVariable String sessionId, @RequestBody ResendDlqRequest request) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        adapter.resendDlqMessage(session, request);
        return Map.of("status", "resent");
    }
}
