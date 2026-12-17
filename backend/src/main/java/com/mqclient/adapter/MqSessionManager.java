package com.mqclient.adapter;

import com.mqclient.model.ConnectionConfig;
import com.mqclient.model.SessionInfo;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class MqSessionManager {
    private final MqAdapterRegistry registry;
    private final Map<String, MqSession> sessions = new ConcurrentHashMap<>();

    public MqSessionManager(MqAdapterRegistry registry) {
        this.registry = registry;
    }

    public SessionInfo openSession(ConnectionConfig config) throws Exception {
        MqAdapter adapter = registry.getAdapter(config.getType());
        MqSession session = adapter.connect(config);
        sessions.put(session.getSessionId(), session);
        return new SessionInfo(session.getSessionId(), config, adapter.getCapabilities(), session.getConnectedAt());
    }

    public MqSession getSession(String sessionId) {
        MqSession session = sessions.get(sessionId);
        if (session == null) {
            throw new NoSuchElementException("会话不存在或已断开: " + sessionId);
        }
        session.touch();
        return session;
    }

    public MqAdapter getAdapterForSession(String sessionId) {
        return registry.getAdapter(getSession(sessionId).getConfig().getType());
    }

    public void closeSession(String sessionId) {
        MqSession session = sessions.remove(sessionId);
        if (session != null) {
            try {
                registry.getAdapter(session.getConfig().getType()).disconnect(session);
            } catch (Exception ignored) {
                session.closeQuietly();
            }
        }
    }

    public List<SessionInfo> listSessions() {
        List<SessionInfo> list = new ArrayList<>();
        for (MqSession s : sessions.values()) {
            MqAdapter adapter = registry.getAdapter(s.getConfig().getType());
            list.add(new SessionInfo(s.getSessionId(), s.getConfig(), adapter.getCapabilities(), s.getConnectedAt()));
        }
        return list;
    }

    @PreDestroy
    public void shutdownAll() {
        for (String id : new ArrayList<>(sessions.keySet())) {
            closeSession(id);
        }
    }
}
