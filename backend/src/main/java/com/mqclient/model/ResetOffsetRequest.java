package com.mqclient.model;

public class ResetOffsetRequest {
    private String topic;
    private String consumerGroup;
    private String strategy = "LATEST"; // EARLIEST | LATEST | TIMESTAMP | OFFSET
    private Long timestampMs;
    private Integer partition;
    private Long offset;
    private String streamId; // For Redis Stream XGROUP SETID

    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }

    public String getConsumerGroup() { return consumerGroup; }
    public void setConsumerGroup(String consumerGroup) { this.consumerGroup = consumerGroup; }

    public String getStrategy() { return strategy; }
    public void setStrategy(String strategy) { this.strategy = strategy; }

    public Long getTimestampMs() { return timestampMs; }
    public void setTimestampMs(Long timestampMs) { this.timestampMs = timestampMs; }

    public Integer getPartition() { return partition; }
    public void setPartition(Integer partition) { this.partition = partition; }

    public Long getOffset() { return offset; }
    public void setOffset(Long offset) { this.offset = offset; }

    public String getStreamId() { return streamId; }
    public void setStreamId(String streamId) { this.streamId = streamId; }
}
