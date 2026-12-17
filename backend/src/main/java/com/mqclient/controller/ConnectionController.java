package com.mqclient.controller;

import com.mqclient.adapter.MqAdapterRegistry;
import com.mqclient.adapter.MqSessionManager;
import com.mqclient.model.ConnectionConfig;
import com.mqclient.model.SessionInfo;
import com.mqclient.model.TestConnectionResult;
import com.mqclient.storage.ConnectionStore;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api")
public class ConnectionController {
    private final ConnectionStore store;
    private final MqAdapterRegistry registry;
    private final MqSessionManager sessionManager;

    public ConnectionController(ConnectionStore store, MqAdapterRegistry registry, MqSessionManager sessionManager) {
        this.store = store;
        this.registry = registry;
        this.sessionManager = sessionManager;
    }

    @GetMapping("/connections")
    public List<ConnectionConfig> list() {
        return store.listAll(true);
    }

    @PostMapping("/connections")
    public ConnectionConfig create(@Valid @RequestBody ConnectionConfig config) {
        config.setId(null);
        return store.save(config);
    }

    @PutMapping("/connections/{id}")
    public ConnectionConfig update(@PathVariable String id, @Valid @RequestBody ConnectionConfig config) {
        config.setId(id);
        return store.save(config);
    }

    @DeleteMapping("/connections/{id}")
    public void delete(@PathVariable String id) {
        store.delete(id);
    }

    @PostMapping("/connections/test")
    public TestConnectionResult test(@Valid @RequestBody ConnectionConfig config) {
        // Resolve masked secrets if testing an existing saved connection
        if (config.getId() != null && !config.getId().isBlank() && "******".equals(config.getPassword())) {
            store.findById(config.getId(), false).ifPresent(existing -> {
                config.setPassword(existing.getPassword());
                if (config.getExtra() != null && existing.getExtra() != null) {
                    existing.getExtra().forEach((k, v) -> {
                        if ("******".equals(config.getExtra().get(k))) {
                            config.getExtra().put(k, v);
                        }
                    });
                }
            });
        }
        return registry.getAdapter(config.getType()).testConnection(config);
    }

    @PostMapping("/connections/{id}/connect")
    public SessionInfo connect(@PathVariable String id) throws Exception {
        ConnectionConfig config = store.findById(id, false)
                .orElseThrow(() -> new NoSuchElementException("连接配置不存在: " + id));
        return sessionManager.openSession(config);
    }

    @PostMapping("/sessions/{sessionId}/disconnect")
    public void disconnect(@PathVariable String sessionId) {
        sessionManager.closeSession(sessionId);
    }

    @GetMapping("/sessions")
    public List<SessionInfo> listSessions() {
        return sessionManager.listSessions();
    }

    @GetMapping("/connections/export")
    public List<ConnectionConfig> exportAll(@RequestParam(defaultValue = "false") boolean includeSecrets) {
        return store.exportAll(includeSecrets);
    }

    @PostMapping("/connections/import")
    public List<ConnectionConfig> importAll(@RequestBody List<ConnectionConfig> configs) {
        return store.importAll(configs);
    }
}
