package com.mqclient.model;

public class TestConnectionResult {
    private boolean success;
    private long latencyMs;
    private String message;
    private String serverVersion;

    public TestConnectionResult() {}

    public static TestConnectionResult ok(long latencyMs, String message, String serverVersion) {
        TestConnectionResult r = new TestConnectionResult();
        r.success = true;
        r.latencyMs = latencyMs;
        r.message = message;
        r.serverVersion = serverVersion;
        return r;
    }

    public static TestConnectionResult fail(long latencyMs, String message) {
        TestConnectionResult r = new TestConnectionResult();
        r.success = false;
        r.latencyMs = latencyMs;
        r.message = message;
        return r;
    }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public long getLatencyMs() { return latencyMs; }
    public void setLatencyMs(long latencyMs) { this.latencyMs = latencyMs; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getServerVersion() { return serverVersion; }
    public void setServerVersion(String serverVersion) { this.serverVersion = serverVersion; }
}
