package com.mqclient.model;

import java.util.HashMap;
import java.util.Map;

public class ResourceSummary {
    private String name;
    private String resourceType; // QUEUE | TOPIC | EXCHANGE | STREAM | PUBSUB | TOPIC_NODE
    private long messageCount;
    private int partitionCount;
    private int consumerCount;
    private String status;
    private Map<String, Object> attributes = new HashMap<>();

    public ResourceSummary() {}

    public ResourceSummary(String name, String resourceType) {
        this.name = name;
        this.resourceType = resourceType;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public long getMessageCount() { return messageCount; }
    public void setMessageCount(long messageCount) { this.messageCount = messageCount; }

    public int getPartitionCount() { return partitionCount; }
    public void setPartitionCount(int partitionCount) { this.partitionCount = partitionCount; }

    public int getConsumerCount() { return consumerCount; }
    public void setConsumerCount(int consumerCount) { this.consumerCount = consumerCount; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Map<String, Object> getAttributes() { return attributes; }
    public void setAttributes(Map<String, Object> attributes) { this.attributes = attributes != null ? attributes : new HashMap<>(); }
}
