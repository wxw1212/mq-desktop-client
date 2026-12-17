package com.mqclient.model;

import java.util.HashMap;
import java.util.Map;

public class BindingRequest {
    private String action = "BIND"; // BIND | UNBIND
    private String sourceExchange;
    private String targetQueue;
    private String routingKey = "";
    private Map<String, Object> arguments = new HashMap<>();

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getSourceExchange() { return sourceExchange; }
    public void setSourceExchange(String sourceExchange) { this.sourceExchange = sourceExchange; }

    public String getTargetQueue() { return targetQueue; }
    public void setTargetQueue(String targetQueue) { this.targetQueue = targetQueue; }

    public String getRoutingKey() { return routingKey; }
    public void setRoutingKey(String routingKey) { this.routingKey = routingKey; }

    public Map<String, Object> getArguments() { return arguments; }
    public void setArguments(Map<String, Object> arguments) { this.arguments = arguments != null ? arguments : new HashMap<>(); }
}
