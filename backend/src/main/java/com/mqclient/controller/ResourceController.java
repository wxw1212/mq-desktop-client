package com.mqclient.controller;

import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.adapter.MqSessionManager;
import com.mqclient.model.ConsumerGroupInfo;
import com.mqclient.model.ResourceDetail;
import com.mqclient.model.ResourceSummary;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/sessions/{sessionId}")
public class ResourceController {
    private final MqSessionManager sessionManager;

    public ResourceController(MqSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    @GetMapping("/resources")
    public List<ResourceSummary> listResources(
            @PathVariable String sessionId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        return adapter.listResources(session, type, keyword);
    }

    @GetMapping("/resources/detail")
    public ResourceDetail getResourceDetail(
            @PathVariable String sessionId,
            @RequestParam(required = false) String resourceType,
            @RequestParam String name) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        return adapter.getResourceDetail(session, resourceType, name);
    }

    @GetMapping("/consumer-groups")
    public List<ConsumerGroupInfo> listConsumerGroups(
            @PathVariable String sessionId,
            @RequestParam(required = false) String topic) throws Exception {
        MqSession session = sessionManager.getSession(sessionId);
        MqAdapter adapter = sessionManager.getAdapterForSession(sessionId);
        return adapter.listConsumerGroups(session, topic);
    }
}
