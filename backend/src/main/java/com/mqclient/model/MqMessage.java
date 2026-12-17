package com.mqclient.model;

import java.util.HashMap;
import java.util.Map;

public class MqMessage {
    private String id;
    private String destination;
    private String payload;
    private String payloadFormat = "text"; // json | text | hex
    private Map<String, String> headers = new HashMap<>();
    private long timestamp;
    private Integer partition;
    private Long offset;
    private String key;
    private String routingKey;
    private String tag;
    private Integer qos;
    private Boolean retained;
    private Boolean redelivered;
    private Map<String, Object> extra = new HashMap<>();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getDestination() { return destination; }
    public void setDestination(String destination) { this.destination = destination; }

    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }

    public String getPayloadFormat() { return payloadFormat; }
    public void setPayloadFormat(String payloadFormat) { this.payloadFormat = payloadFormat; }

    public Map<String, String> getHeaders() { return headers; }
    public void setHeaders(Map<String, String> headers) { this.headers = headers != null ? headers : new HashMap<>(); }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public Integer getPartition() { return partition; }
    public void setPartition(Integer partition) { this.partition = partition; }

    public Long getOffset() { return offset; }
    public void setOffset(Long offset) { this.offset = offset; }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }

    public String getRoutingKey() { return routingKey; }
    public void setRoutingKey(String routingKey) { this.routingKey = routingKey; }

    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }

    public Integer getQos() { return qos; }
    public void setQos(Integer qos) { this.qos = qos; }

    public Boolean getRetained() { return retained; }
    public void setRetained(Boolean retained) { this.retained = retained; }

    public Boolean getRedelivered() { return redelivered; }
    public void setRedelivered(Boolean redelivered) { this.redelivered = redelivered; }

    public Map<String, Object> getExtra() { return extra; }
    public void setExtra(Map<String, Object> extra) { this.extra = extra != null ? extra : new HashMap<>(); }
}
