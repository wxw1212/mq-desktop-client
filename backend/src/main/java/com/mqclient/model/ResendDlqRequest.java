package com.mqclient.model;

import java.util.Map;

public class ResendDlqRequest {
    private String sourceDlq;
    private String consumerGroup;
    private String targetDestination;
    private String routingKey;
    private String messageId;
    private String payload;
    private Map<String, String> headers;

    public String getSourceDlq() { return sourceDlq; }
    public void setSourceDlq(String sourceDlq) { this.sourceDlq = sourceDlq; }

    public String getConsumerGroup() { return consumerGroup; }
    public void setConsumerGroup(String consumerGroup) { this.consumerGroup = consumerGroup; }

    public String getTargetDestination() { return targetDestination; }
    public void setTargetDestination(String targetDestination) { this.targetDestination = targetDestination; }

    public String getRoutingKey() { return routingKey; }
    public void setRoutingKey(String routingKey) { this.routingKey = routingKey; }

    public String getMessageId() { return messageId; }
    public void setMessageId(String messageId) { this.messageId = messageId; }

    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }

    public Map<String, String> getHeaders() { return headers; }
    public void setHeaders(Map<String, String> headers) { this.headers = headers; }
}
