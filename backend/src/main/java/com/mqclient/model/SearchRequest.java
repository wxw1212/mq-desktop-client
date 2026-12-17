package com.mqclient.model;

public class SearchRequest {
    private String destination;
    private String resourceType;
    private String keyword;
    private String messageId;
    private String key;
    private String tag;
    private Long startTimeMs;
    private Long endTimeMs;
    private int limit = 50;

    public String getDestination() { return destination; }
    public void setDestination(String destination) { this.destination = destination; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public String getKeyword() { return keyword; }
    public void setKeyword(String keyword) { this.keyword = keyword; }

    public String getMessageId() { return messageId; }
    public void setMessageId(String messageId) { this.messageId = messageId; }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }

    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }

    public Long getStartTimeMs() { return startTimeMs; }
    public void setStartTimeMs(Long startTimeMs) { this.startTimeMs = startTimeMs; }

    public Long getEndTimeMs() { return endTimeMs; }
    public void setEndTimeMs(Long endTimeMs) { this.endTimeMs = endTimeMs; }

    public int getLimit() { return limit; }
    public void setLimit(int limit) { this.limit = limit; }
}
