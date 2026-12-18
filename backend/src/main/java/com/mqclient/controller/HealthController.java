package com.mqclient.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    @Value("${mq.client.auth-token:}")
    private String authToken;

    @GetMapping
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "version", "1.0.0",
                "authRequired", authToken != null && !authToken.isBlank(),
                "timestamp", System.currentTimeMillis()
        );
    }
}
