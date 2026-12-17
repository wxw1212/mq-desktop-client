package com.mqclient.model;

import java.util.HashMap;
import java.util.Map;

public class CreateResourceRequest {
    private String name;
    private String resourceType; // QUEUE | TOPIC | EXCHANGE | STREAM
    private Integer partitions = 4;
    private Integer replicationFactor = 1;
    private String exchangeType = "topic"; // direct | fanout | topic | headers
    private boolean durable = true;
    private boolean autoDelete = false;
    private String groupName; // for Redis Stream group creation
    private Map<String, Object> extra = new HashMap<>();

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public Integer getPartitions() { return partitions; }
    public void setPartitions(Integer partitions) { this.partitions = partitions; }

    public Integer getReplicationFactor() { return replicationFactor; }
    public void setReplicationFactor(Integer replicationFactor) { this.replicationFactor = replicationFactor; }

    public String getExchangeType() { return exchangeType; }
    public void setExchangeType(String exchangeType) { this.exchangeType = exchangeType; }

    public boolean isDurable() { return durable; }
    public void setDurable(boolean durable) { this.durable = durable; }

    public boolean isAutoDelete() { return autoDelete; }
    public void setAutoDelete(boolean autoDelete) { this.autoDelete = autoDelete; }

    public String getGroupName() { return groupName; }
    public void setGroupName(String groupName) { this.groupName = groupName; }

    public Map<String, Object> getExtra() { return extra; }
    public void setExtra(Map<String, Object> extra) { this.extra = extra != null ? extra : new HashMap<>(); }
}
