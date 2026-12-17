package com.mqclient.model;

public class DlqListRequest {
    private String dlqName; // RabbitMQ DLQ queue / ActiveMQ DLQ / Kafka DLQ topic
    private String consumerGroup; // RocketMQ %DLQ%<group>
    private int limit = 50;

    public String getDlqName() { return dlqName; }
    public void setDlqName(String dlqName) { this.dlqName = dlqName; }

    public String getConsumerGroup() { return consumerGroup; }
    public void setConsumerGroup(String consumerGroup) { this.consumerGroup = consumerGroup; }

    public int getLimit() { return limit; }
    public void setLimit(int limit) { this.limit = limit; }
}
