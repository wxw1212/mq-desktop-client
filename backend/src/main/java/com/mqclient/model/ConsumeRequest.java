package com.mqclient.model;

public class ConsumeRequest {
    private String destination;
    private String resourceType;
    private String consumerGroup;
    private String subscriptionFilter; // MQTT wildcard / RocketMQ tag / Redis pattern
    private int qos = 1;
    private String startFrom = "LATEST"; // LATEST | EARLIEST

    public String getDestination() { return destination; }
    public void setDestination(String destination) { this.destination = destination; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public String getConsumerGroup() { return consumerGroup; }
    public void setConsumerGroup(String consumerGroup) { this.consumerGroup = consumerGroup; }

    public String getSubscriptionFilter() { return subscriptionFilter; }
    public void setSubscriptionFilter(String subscriptionFilter) { this.subscriptionFilter = subscriptionFilter; }

    public int getQos() { return qos; }
    public void setQos(int qos) { this.qos = qos; }

    public String getStartFrom() { return startFrom; }
    public void setStartFrom(String startFrom) { this.startFrom = startFrom; }
}
