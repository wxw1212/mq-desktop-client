package com.mqclient.model;

public class PeekRequest {
    private String destination;
    private String resourceType;
    private int limit = 50;
    private Integer partition;
    private Long offset;
    private String startFrom = "LATEST"; // LATEST | EARLIEST | OFFSET

    public String getDestination() { return destination; }
    public void setDestination(String destination) { this.destination = destination; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public int getLimit() { return limit; }
    public void setLimit(int limit) { this.limit = limit; }

    public Integer getPartition() { return partition; }
    public void setPartition(Integer partition) { this.partition = partition; }

    public Long getOffset() { return offset; }
    public void setOffset(Long offset) { this.offset = offset; }

    public String getStartFrom() { return startFrom; }
    public void setStartFrom(String startFrom) { this.startFrom = startFrom; }
}
