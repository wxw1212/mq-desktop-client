package com.mqclient.adapter.rocketmq;

import com.mqclient.adapter.AdapterUtils;
import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.model.*;
import org.apache.rocketmq.acl.common.AclClientRPCHook;
import org.apache.rocketmq.acl.common.SessionCredentials;
import org.apache.rocketmq.client.consumer.DefaultLitePullConsumer;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.TopicConfig;
import org.apache.rocketmq.remoting.protocol.admin.ConsumeStats;
import org.apache.rocketmq.remoting.protocol.admin.OffsetWrapper;
import org.apache.rocketmq.remoting.protocol.admin.TopicOffset;
import org.apache.rocketmq.remoting.protocol.admin.TopicStatsTable;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.common.message.MessageQueue;
import org.apache.rocketmq.remoting.RPCHook;
import org.apache.rocketmq.remoting.protocol.body.ClusterInfo;
import org.apache.rocketmq.remoting.protocol.body.GroupList;
import org.apache.rocketmq.remoting.protocol.body.TopicList;
import org.apache.rocketmq.remoting.protocol.route.BrokerData;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

@Component
public class RocketMqAdapter implements MqAdapter {

    @Override
    public MqType getType() {
        return MqType.ROCKETMQ;
    }

    @Override
    public Set<Capability> getCapabilities() {
        return EnumSet.of(
                Capability.TOPICS,
                Capability.CONSUMER_GROUPS,
                Capability.PEEK_MESSAGES,
                Capability.LIVE_CONSUME,
                Capability.PUBLISH,
                Capability.DELAY_MESSAGE,
                Capability.SEARCH_MESSAGES,
                Capability.CREATE_RESOURCE,
                Capability.DELETE_RESOURCE,
                Capability.RESET_OFFSET,
                Capability.DLQ_MANAGEMENT
        );
    }

    @Override
    public TestConnectionResult testConnection(ConnectionConfig config) {
        long start = System.currentTimeMillis();
        DefaultMQAdminExt admin = buildAdmin(config);
        try {
            admin.start();
            ClusterInfo cluster = admin.examineBrokerClusterInfo();
            int brokers = cluster.getBrokerAddrTable() != null ? cluster.getBrokerAddrTable().size() : 0;
            return TestConnectionResult.ok(System.currentTimeMillis() - start,
                    "连接 RocketMQ 成功 (Brokers: " + brokers + ")", "RocketMQ");
        } catch (Exception e) {
            return TestConnectionResult.fail(System.currentTimeMillis() - start, e.getMessage());
        } finally {
            try { admin.shutdown(); } catch (Exception ignored) {}
        }
    }

    @Override
    public MqSession connect(ConnectionConfig config) throws Exception {
        DefaultMQAdminExt admin = buildAdmin(config);
        admin.start();

        RPCHook hook = buildAclHook(config);
        DefaultMQProducer producer = new DefaultMQProducer("mq_client_prod_" + UUID.randomUUID().toString().substring(0, 8), hook);
        producer.setNamesrvAddr(resolveNameServer(config));
        producer.setSendMsgTimeout(6000);
        producer.start();

        MqSession session = new MqSession(UUID.randomUUID().toString(), config);
        session.setAttribute("admin", admin);
        session.setAttribute("producer", producer);
        session.setCloseCallback(() -> {
            try { producer.shutdown(); } catch (Exception ignored) {}
            try { admin.shutdown(); } catch (Exception ignored) {}
        });
        return session;
    }

    @Override
    public void disconnect(MqSession session) {
        session.closeQuietly();
    }

    @Override
    public List<ResourceSummary> listResources(MqSession session, String resourceType, String keyword) throws Exception {
        DefaultMQAdminExt admin = session.getAttribute("admin");
        boolean showSystem = session.getConfig().extraBool("showSystemTopics", false);
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        TopicList topicList = admin.fetchAllTopicList();
        List<ResourceSummary> result = new ArrayList<>();

        for (String topic : topicList.getTopicList()) {
            if (!showSystem && isSystemTopic(topic)) continue;
            if (!kw.isEmpty() && !topic.toLowerCase(Locale.ROOT).contains(kw)) continue;
            ResourceSummary rs = new ResourceSummary(topic, topic.startsWith("%DLQ%") ? "DLQ" : "TOPIC");
            try {
                TopicStatsTable stats = admin.examineTopicStats(topic);
                long total = 0;
                for (TopicOffset to : stats.getOffsetTable().values()) {
                    total += Math.max(0L, to.getMaxOffset() - to.getMinOffset());
                }
                rs.setMessageCount(total);
                rs.setPartitionCount(stats.getOffsetTable().size());
            } catch (Exception ignored) {}
            rs.setStatus("active");
            result.add(rs);
        }
        result.sort(Comparator.comparing(ResourceSummary::getName));
        return result;
    }

    @Override
    public ResourceDetail getResourceDetail(MqSession session, String resourceType, String name) throws Exception {
        DefaultMQAdminExt admin = session.getAttribute("admin");
        ResourceDetail detail = new ResourceDetail();
        detail.setName(name);
        detail.setResourceType("TOPIC");

        TopicStatsTable stats = admin.examineTopicStats(name);
        long total = 0;
        for (Map.Entry<MessageQueue, TopicOffset> e : stats.getOffsetTable().entrySet()) {
            MessageQueue mq = e.getKey();
            TopicOffset off = e.getValue();
            long count = Math.max(0L, off.getMaxOffset() - off.getMinOffset());
            total += count;
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("broker", mq.getBrokerName());
            pm.put("queueId", mq.getQueueId());
            pm.put("minOffset", off.getMinOffset());
            pm.put("maxOffset", off.getMaxOffset());
            pm.put("messageCount", count);
            pm.put("lastUpdate", off.getLastUpdateTimestamp());
            detail.getPartitions().add(pm);
        }
        detail.setMessageCount(total);
        detail.setConsumerGroups(listConsumerGroups(session, name));
        return detail;
    }

    @Override
    public List<ConsumerGroupInfo> listConsumerGroups(MqSession session, String topic) throws Exception {
        if (topic == null || topic.isBlank()) return List.of();
        DefaultMQAdminExt admin = session.getAttribute("admin");
        List<ConsumerGroupInfo> list = new ArrayList<>();
        try {
            GroupList groups = admin.queryTopicConsumeByWho(topic);
            if (groups != null && groups.getGroupList() != null) {
                for (String group : groups.getGroupList()) {
                    ConsumerGroupInfo info = new ConsumerGroupInfo();
                    info.setGroupId(group);
                    try {
                        ConsumeStats cs = admin.examineConsumeStats(group, topic);
                        long totalDiff = 0;
                        for (Map.Entry<MessageQueue, OffsetWrapper> e : cs.getOffsetTable().entrySet()) {
                            long diff = Math.max(0L, e.getValue().getBrokerOffset() - e.getValue().getConsumerOffset());
                            totalDiff += diff;
                            Map<String, Object> po = new LinkedHashMap<>();
                            po.put("broker", e.getKey().getBrokerName());
                            po.put("queueId", e.getKey().getQueueId());
                            po.put("brokerOffset", e.getValue().getBrokerOffset());
                            po.put("consumerOffset", e.getValue().getConsumerOffset());
                            po.put("lag", diff);
                            info.getPartitionOffsets().add(po);
                        }
                        info.setTotalLag(totalDiff);
                        info.setState("ONLINE");
                    } catch (Exception ex) {
                        info.setState("OFFLINE");
                    }
                    list.add(info);
                }
            }
        } catch (Exception ignored) {}
        return list;
    }

    @Override
    public String publishMessage(MqSession session, PublishRequest request) throws Exception {
        DefaultMQProducer producer = session.getAttribute("producer");
        byte[] body = (request.getPayload() != null ? request.getPayload() : "").getBytes(StandardCharsets.UTF_8);
        Message msg = new Message(request.getDestination(), request.getTag(), request.getKey(), body);
        if (request.getDelayLevel() != null && request.getDelayLevel() > 0) {
            msg.setDelayTimeLevel(request.getDelayLevel());
        }
        if (request.getHeaders() != null) {
            request.getHeaders().forEach(msg::putUserProperty);
        }
        SendResult res = producer.send(msg);
        return res.getMsgId();
    }

    @Override
    public List<MqMessage> peekMessages(MqSession session, PeekRequest request) throws Exception {
        DefaultMQAdminExt admin = session.getAttribute("admin");
        int limit = Math.max(1, Math.min(request.getLimit(), 200));
        DefaultLitePullConsumer consumer = buildPullConsumer(session.getConfig());
        List<MqMessage> result = new ArrayList<>();
        try {
            consumer.start();
            Collection<MessageQueue> mqs = consumer.fetchMessageQueues(request.getDestination());
            if (mqs == null || mqs.isEmpty()) return List.of();
            consumer.assign(mqs);
            int perQueue = Math.max(1, (int) Math.ceil((double) limit / mqs.size()));
            for (MessageQueue mq : mqs) {
                long min = admin.minOffset(mq);
                long max = admin.maxOffset(mq);
                long target = "EARLIEST".equalsIgnoreCase(request.getStartFrom())
                        ? min
                        : Math.max(min, max - perQueue);
                consumer.seek(mq, target);
            }
            long deadline = System.currentTimeMillis() + 3000;
            while (result.size() < limit && System.currentTimeMillis() < deadline) {
                List<MessageExt> polled = consumer.poll(500);
                if (polled == null || polled.isEmpty()) break;
                for (MessageExt ext : polled) {
                    result.add(mapMessage(ext));
                    if (result.size() >= limit) break;
                }
            }
        } finally {
            try { consumer.shutdown(); } catch (Exception ignored) {}
        }
        result.sort(Comparator.comparingLong(MqMessage::getTimestamp).reversed());
        return result;
    }

    @Override
    public List<MqMessage> searchMessages(MqSession session, SearchRequest request) throws Exception {
        DefaultMQAdminExt admin = session.getAttribute("admin");
        if (request.getMessageId() != null && !request.getMessageId().isBlank()) {
            MessageExt ext = admin.viewMessage(request.getDestination(), request.getMessageId().trim());
            return ext != null ? List.of(mapMessage(ext)) : List.of();
        }
        if (request.getKey() != null && !request.getKey().isBlank()) {
            long begin = request.getStartTimeMs() != null ? request.getStartTimeMs() : System.currentTimeMillis() - 86400_000L * 7;
            long end = request.getEndTimeMs() != null ? request.getEndTimeMs() : System.currentTimeMillis();
            var qr = admin.queryMessage(request.getDestination(), request.getKey().trim(), request.getLimit(), begin, end);
            List<MqMessage> list = new ArrayList<>();
            if (qr != null && qr.getMessageList() != null) {
                for (MessageExt ext : qr.getMessageList()) {
                    list.add(mapMessage(ext));
                }
            }
            return list;
        }
        PeekRequest peek = new PeekRequest();
        peek.setDestination(request.getDestination());
        peek.setLimit(Math.max(request.getLimit() * 2, 100));
        List<MqMessage> out = new ArrayList<>();
        for (MqMessage m : peekMessages(session, peek)) {
            if (AdapterUtils.matchesSearch(m, request)) {
                out.add(m);
            }
        }
        return out;
    }

    @Override
    public AutoCloseable startLiveConsume(MqSession session, ConsumeRequest request, Consumer<MqMessage> onMessage, Consumer<Throwable> onError) throws Exception {
        DefaultLitePullConsumer consumer = buildPullConsumer(session.getConfig());
        consumer.start();
        Collection<MessageQueue> mqs = consumer.fetchMessageQueues(request.getDestination());
        consumer.assign(mqs);
        if (!"EARLIEST".equalsIgnoreCase(request.getStartFrom())) {
            for (MessageQueue mq : mqs) {
                consumer.seekToEnd(mq);
            }
        }
        AtomicBoolean running = new AtomicBoolean(true);
        Thread thread = new Thread(() -> {
            try {
                while (running.get()) {
                    List<MessageExt> list = consumer.poll(600);
                    if (list != null) {
                        for (MessageExt ext : list) {
                            if (request.getSubscriptionFilter() != null && !request.getSubscriptionFilter().isBlank()
                                    && !"*".equals(request.getSubscriptionFilter())) {
                                if (!request.getSubscriptionFilter().equals(ext.getTags())) continue;
                            }
                            onMessage.accept(mapMessage(ext));
                        }
                    }
                }
            } catch (Exception e) {
                if (running.get()) onError.accept(e);
            } finally {
                try { consumer.shutdown(); } catch (Exception ignored) {}
            }
        }, "rocketmq-live-" + request.getDestination());
        thread.setDaemon(true);
        thread.start();
        return () -> running.set(false);
    }

    @Override
    public void createResource(MqSession session, CreateResourceRequest request) throws Exception {
        DefaultMQAdminExt admin = session.getAttribute("admin");
        ClusterInfo clusterInfo = admin.examineBrokerClusterInfo();
        int queues = request.getPartitions() != null ? request.getPartitions() : 8;
        TopicConfig topicConfig = new TopicConfig(request.getName(), queues, queues, 6);
        for (BrokerData bd : clusterInfo.getBrokerAddrTable().values()) {
            String masterAddr = bd.getBrokerAddrs().get(0L);
            if (masterAddr != null) {
                admin.createAndUpdateTopicConfig(masterAddr, topicConfig);
            }
        }
    }

    @Override
    public void deleteResource(MqSession session, String resourceType, String name) throws Exception {
        DefaultMQAdminExt admin = session.getAttribute("admin");
        ClusterInfo clusterInfo = admin.examineBrokerClusterInfo();
        Set<String> clusterNames = clusterInfo.getClusterAddrTable().keySet();
        admin.deleteTopic(name, String.join(",", clusterNames));
    }

    @Override
    public void resetOffset(MqSession session, ResetOffsetRequest request) throws Exception {
        DefaultMQAdminExt admin = session.getAttribute("admin");
        long ts;
        if ("EARLIEST".equalsIgnoreCase(request.getStrategy())) {
            ts = 0L;
        } else if ("TIMESTAMP".equalsIgnoreCase(request.getStrategy()) && request.getTimestampMs() != null) {
            ts = request.getTimestampMs();
        } else {
            ts = System.currentTimeMillis();
        }
        admin.resetOffsetByTimestamp(request.getTopic(), request.getConsumerGroup(), ts, true);
    }

    @Override
    public List<MqMessage> listDlqMessages(MqSession session, DlqListRequest request) throws Exception {
        String dlqTopic = request.getDlqName();
        if ((dlqTopic == null || dlqTopic.isBlank()) && request.getConsumerGroup() != null) {
            dlqTopic = "%DLQ%" + request.getConsumerGroup().trim();
        }
        PeekRequest peek = new PeekRequest();
        peek.setDestination(dlqTopic);
        peek.setLimit(request.getLimit());
        return peekMessages(session, peek);
    }

    @Override
    public void resendDlqMessage(MqSession session, ResendDlqRequest request) throws Exception {
        PublishRequest pub = new PublishRequest();
        pub.setDestination(request.getTargetDestination());
        pub.setPayload(request.getPayload());
        pub.setHeaders(request.getHeaders());
        publishMessage(session, pub);
    }

    private DefaultMQAdminExt buildAdmin(ConnectionConfig cfg) {
        DefaultMQAdminExt admin = new DefaultMQAdminExt(buildAclHook(cfg));
        admin.setInstanceName("mq_admin_" + UUID.randomUUID().toString().substring(0, 8));
        admin.setNamesrvAddr(resolveNameServer(cfg));
        return admin;
    }

    private DefaultLitePullConsumer buildPullConsumer(ConnectionConfig cfg) {
        DefaultLitePullConsumer consumer = new DefaultLitePullConsumer(
                "mq_client_peek_" + UUID.randomUUID().toString().substring(0, 8), buildAclHook(cfg));
        consumer.setNamesrvAddr(resolveNameServer(cfg));
        consumer.setAutoCommit(false);
        consumer.setPullBatchSize(32);
        return consumer;
    }

    private String resolveNameServer(ConnectionConfig cfg) {
        String ns = cfg.extraStr("nameServer", "");
        if (!ns.isBlank()) return ns;
        int port = cfg.getPort() != null ? cfg.getPort() : 9876;
        return cfg.getHost() + ":" + port;
    }

    private RPCHook buildAclHook(ConnectionConfig cfg) {
        String ak = cfg.extraStr("accessKey", cfg.getUsername() != null ? cfg.getUsername() : "");
        String sk = cfg.extraStr("secretKey", cfg.getPassword() != null ? cfg.getPassword() : "");
        if (!ak.isBlank() && !sk.isBlank()) {
            return new AclClientRPCHook(new SessionCredentials(ak, sk));
        }
        return null;
    }

    private boolean isSystemTopic(String topic) {
        return topic.startsWith("RMQ_SYS_") || topic.startsWith("TBW") || topic.startsWith("BenchmarkTest")
                || topic.equals("SELF_TEST_TOPIC") || topic.equals("OFFSET_MOVED_EVENT") || topic.equals("SCHEDULE_TOPIC_XXXX");
    }

    private MqMessage mapMessage(MessageExt ext) {
        MqMessage msg = new MqMessage();
        msg.setId(ext.getMsgId());
        msg.setDestination(ext.getTopic());
        msg.setPartition(ext.getQueueId());
        msg.setOffset(ext.getQueueOffset());
        msg.setKey(ext.getKeys());
        msg.setTag(ext.getTags());
        msg.setTimestamp(ext.getBornTimestamp());
        byte[] body = ext.getBody();
        String fmt = AdapterUtils.detectPayloadFormat(body);
        msg.setPayloadFormat(fmt);
        msg.setPayload(AdapterUtils.bytesToDisplay(body, fmt));
        msg.setHeaders(ext.getProperties() != null ? new LinkedHashMap<>(ext.getProperties()) : Map.of());
        return msg;
    }
}
