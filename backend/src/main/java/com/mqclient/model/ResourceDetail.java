package com.mqclient.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ResourceDetail {
    private String name;
    private String resourceType;
    private long messageCount;
    private int consumerCount;
    private List<Map<String, Object>> partitions = new ArrayList<>();
    private List<Map<String, Object>> bindings = new ArrayList<>();
    private List<ConsumerGroupInfo> consumerGroups = new ArrayList<>();
    private Map<String, Object> config = new HashMap<>();

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public long getMessageCount() { return messageCount; }
    public void setMessageCount(long messageCount) { this.messageCount = messageCount; }

    public int getConsumerCount() { return consumerCount; }
    public void setConsumerCount(int consumerCount) { this.consumerCount = consumerCount; }

    public List<Map<String, Object>> getPartitions() { return partitions; }
    public void setPartitions(List<Map<String, Object>> partitions) { this.partitions = partitions; }

    public List<Map<String, Object>> getBindings() { return bindings; }
    public void setBindings(List<Map<String, Object>> bindings) { this.bindings = bindings; }

    public List<ConsumerGroupInfo> getConsumerGroups() { return consumerGroups; }
    public void setConsumerGroups(List<ConsumerGroupInfo> consumerGroups) { this.consumerGroups = consumerGroups; }

    public Map<String, Object> getConfig() { return config; }
    public void setConfig(Map<String, Object> config) { this.config = config; }
}
