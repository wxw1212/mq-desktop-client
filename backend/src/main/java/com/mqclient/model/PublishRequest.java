package com.mqclient.model;

import java.util.HashMap;
import java.util.Map;

public class PublishRequest {
    private String destination;
    private String resourceType; // QUEUE | TOPIC | EXCHANGE | STREAM | PUBSUB
    private String payload;
    private Map<String, String> headers = new HashMap<>();
    private String routingKey;
    private String key;
    private Integer partition;
    private String tag;
    private Integer delayLevel;
    private Long ttlMs;
    private Integer qos = 1;
    private boolean retained;
    private boolean persistent = true;
    private Map<String, Object> extra = new HashMap<>();

    public String getDestination() { return destination; }
    public void setDestination(String destination) { this.destination = destination; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }

    public Map<String, String> getHeaders() { return headers; }
    public void setHeaders(Map<String, String> headers) { this.headers = headers != null ? headers : new HashMap<>(); }

    public String getRoutingKey() { return routingKey; }
    public void setRoutingKey(String routingKey) { this.routingKey = routingKey; }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }

    public Integer getPartition() { return partition; }
    public void setPartition(Integer partition) { this.partition = partition; }

    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }

    public Integer getDelayLevel() { return delayLevel; }
    public void setDelayLevel(Integer delayLevel) { this.delayLevel = delayLevel; }

    public Long getTtlMs() { return ttlMs; }
    public void setTtlMs(Long ttlMs) { this.ttlMs = ttlMs; }

    public Integer getQos() { return qos; }
    public void setQos(Integer qos) { this.qos = qos; }

    public boolean isRetained() { return retained; }
    public void setRetained(boolean retained) { this.retained = retained; }

    public boolean isPersistent() { return persistent; }
    public void setPersistent(boolean persistent) { this.persistent = persistent; }

    public Map<String, Object> getExtra() { return extra; }
    public void setExtra(Map<String, Object> extra) { this.extra = extra != null ? extra : new HashMap<>(); }
}
