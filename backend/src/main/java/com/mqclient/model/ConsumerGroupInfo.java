package com.mqclient.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ConsumerGroupInfo {
    private String groupId;
    private String state;
    private long totalLag;
    private int memberCount;
    private List<Map<String, Object>> partitionOffsets = new ArrayList<>();

    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public long getTotalLag() { return totalLag; }
    public void setTotalLag(long totalLag) { this.totalLag = totalLag; }

    public int getMemberCount() { return memberCount; }
    public void setMemberCount(int memberCount) { this.memberCount = memberCount; }

    public List<Map<String, Object>> getPartitionOffsets() { return partitionOffsets; }
    public void setPartitionOffsets(List<Map<String, Object>> partitionOffsets) { this.partitionOffsets = partitionOffsets; }
}
