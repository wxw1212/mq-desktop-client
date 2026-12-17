package com.mqclient.adapter;

import com.mqclient.model.ConnectionConfig;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MqSession {
    private final String sessionId;
    private final ConnectionConfig config;
    private final long connectedAt;
    private volatile long lastActiveAt;
    private final Map<String, Object> attributes = new ConcurrentHashMap<>();
    private AutoCloseable closeCallback;

    public MqSession(String sessionId, ConnectionConfig config) {
        this.sessionId = sessionId;
        this.config = config;
        this.connectedAt = System.currentTimeMillis();
        this.lastActiveAt = this.connectedAt;
    }

    public String getSessionId() { return sessionId; }
    public ConnectionConfig getConfig() { return config; }
    public long getConnectedAt() { return connectedAt; }
    public long getLastActiveAt() { return lastActiveAt; }
    public void touch() { this.lastActiveAt = System.currentTimeMillis(); }

    public void setAttribute(String key, Object value) {
        if (value == null) {
            attributes.remove(key);
        } else {
            attributes.put(key, value);
        }
    }

    @SuppressWarnings("unchecked")
    public <T> T getAttribute(String key) {
        return (T) attributes.get(key);
    }

    public void setCloseCallback(AutoCloseable closeCallback) {
        this.closeCallback = closeCallback;
    }

    public void closeQuietly() {
        if (closeCallback != null) {
            try {
                closeCallback.close();
            } catch (Exception ignored) {
            }
        }
    }
}
