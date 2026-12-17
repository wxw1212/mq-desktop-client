package com.mqclient.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.HashMap;
import java.util.Map;

public class ConnectionConfig {
    private String id;
    @NotBlank(message = "连接名称不能为空")
    private String name;
    @NotNull(message = "MQ 类型不能为空")
    private MqType type;
    private String groupName = "默认分组";
    private String env = "dev"; // dev | test | staging | prod
    private String host = "127.0.0.1";
    private Integer port;
    private String username;
    private String password;
    private boolean tlsEnabled;
    private boolean tlsSkipVerify;
    private String tlsCaCert;
    private String tlsClientCert;
    private String tlsClientKey;
    private Map<String, Object> extra = new HashMap<>();
    private Long createdAt;
    private Long updatedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public MqType getType() { return type; }
    public void setType(MqType type) { this.type = type; }

    public String getGroupName() { return groupName; }
    public void setGroupName(String groupName) { this.groupName = groupName; }

    public String getEnv() { return env; }
    public void setEnv(String env) { this.env = env; }

    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }

    public Integer getPort() { return port; }
    public void setPort(Integer port) { this.port = port; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public boolean isTlsEnabled() { return tlsEnabled; }
    public void setTlsEnabled(boolean tlsEnabled) { this.tlsEnabled = tlsEnabled; }

    public boolean isTlsSkipVerify() { return tlsSkipVerify; }
    public void setTlsSkipVerify(boolean tlsSkipVerify) { this.tlsSkipVerify = tlsSkipVerify; }

    public String getTlsCaCert() { return tlsCaCert; }
    public void setTlsCaCert(String tlsCaCert) { this.tlsCaCert = tlsCaCert; }

    public String getTlsClientCert() { return tlsClientCert; }
    public void setTlsClientCert(String tlsClientCert) { this.tlsClientCert = tlsClientCert; }

    public String getTlsClientKey() { return tlsClientKey; }
    public void setTlsClientKey(String tlsClientKey) { this.tlsClientKey = tlsClientKey; }

    public Map<String, Object> getExtra() { return extra; }
    public void setExtra(Map<String, Object> extra) { this.extra = extra != null ? extra : new HashMap<>(); }

    public Long getCreatedAt() { return createdAt; }
    public void setCreatedAt(Long createdAt) { this.createdAt = createdAt; }

    public Long getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Long updatedAt) { this.updatedAt = updatedAt; }

    public String extraStr(String key, String defaultVal) {
        if (extra == null) return defaultVal;
        Object val = extra.get(key);
        return val != null && !val.toString().isBlank() ? val.toString() : defaultVal;
    }

    public int extraInt(String key, int defaultVal) {
        if (extra == null) return defaultVal;
        Object val = extra.get(key);
        if (val instanceof Number n) return n.intValue();
        if (val != null) {
            try { return Integer.parseInt(val.toString().trim()); } catch (NumberFormatException ignored) {}
        }
        return defaultVal;
    }

    public boolean extraBool(String key, boolean defaultVal) {
        if (extra == null) return defaultVal;
        Object val = extra.get(key);
        if (val instanceof Boolean b) return b;
        if (val != null) return Boolean.parseBoolean(val.toString());
        return defaultVal;
    }
}
