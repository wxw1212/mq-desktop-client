package com.mqclient.model;

import java.util.Set;

public class SessionInfo {
    private String sessionId;
    private String connectionId;
    private String connectionName;
    private MqType type;
    private String env;
    private Set<Capability> capabilities;
    private long connectedAt;

    public SessionInfo() {}

    public SessionInfo(String sessionId, ConnectionConfig config, Set<Capability> capabilities, long connectedAt) {
        this.sessionId = sessionId;
        this.connectionId = config.getId();
        this.connectionName = config.getName();
        this.type = config.getType();
        this.env = config.getEnv();
        this.capabilities = capabilities;
        this.connectedAt = connectedAt;
    }

    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }

    public String getConnectionId() { return connectionId; }
    public void setConnectionId(String connectionId) { this.connectionId = connectionId; }

    public String getConnectionName() { return connectionName; }
    public void setConnectionName(String connectionName) { this.connectionName = connectionName; }

    public MqType getType() { return type; }
    public void setType(MqType type) { this.type = type; }

    public String getEnv() { return env; }
    public void setEnv(String env) { this.env = env; }

    public Set<Capability> getCapabilities() { return capabilities; }
    public void setCapabilities(Set<Capability> capabilities) { this.capabilities = capabilities; }

    public long getConnectedAt() { return connectedAt; }
    public void setConnectedAt(long connectedAt) { this.connectedAt = connectedAt; }
}
