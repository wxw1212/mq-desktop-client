package com.mqclient.adapter;

import com.mqclient.model.*;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public interface MqAdapter {
    MqType getType();

    Set<Capability> getCapabilities();

    TestConnectionResult testConnection(ConnectionConfig config);

    MqSession connect(ConnectionConfig config) throws Exception;

    void disconnect(MqSession session);

    List<ResourceSummary> listResources(MqSession session, String resourceType, String keyword) throws Exception;

    ResourceDetail getResourceDetail(MqSession session, String resourceType, String name) throws Exception;

    default List<ConsumerGroupInfo> listConsumerGroups(MqSession session, String topic) throws Exception {
        return List.of();
    }

    String publishMessage(MqSession session, PublishRequest request) throws Exception;

    List<MqMessage> peekMessages(MqSession session, PeekRequest request) throws Exception;

    default List<MqMessage> searchMessages(MqSession session, SearchRequest request) throws Exception {
        throw new UnsupportedOperationException("当前 MQ 暂不支持消息检索");
    }

    AutoCloseable startLiveConsume(MqSession session, ConsumeRequest request, Consumer<MqMessage> onMessage, Consumer<Throwable> onError) throws Exception;

    default void createResource(MqSession session, CreateResourceRequest request) throws Exception {
        throw new UnsupportedOperationException("当前 MQ 暂不支持创建资源");
    }

    default void deleteResource(MqSession session, String resourceType, String name) throws Exception {
        throw new UnsupportedOperationException("当前 MQ 暂不支持删除资源");
    }

    default void purgeResource(MqSession session, String resourceType, String name) throws Exception {
        throw new UnsupportedOperationException("当前 MQ 暂不支持清空消息");
    }

    default void manageBinding(MqSession session, BindingRequest request) throws Exception {
        throw new UnsupportedOperationException("当前 MQ 不支持绑定管理");
    }

    default void resetOffset(MqSession session, ResetOffsetRequest request) throws Exception {
        throw new UnsupportedOperationException("当前 MQ 不支持重置位点");
    }

    default List<MqMessage> listDlqMessages(MqSession session, DlqListRequest request) throws Exception {
        throw new UnsupportedOperationException("当前 MQ 不支持死信队列管理");
    }

    default void resendDlqMessage(MqSession session, ResendDlqRequest request) throws Exception {
        throw new UnsupportedOperationException("当前 MQ 不支持死信消息重发");
    }
}
