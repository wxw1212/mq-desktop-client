package com.mqclient.adapter.kafka;

import com.mqclient.adapter.AdapterUtils;
import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.model.*;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

@Component
public class KafkaAdapter implements MqAdapter {

    @Override
    public MqType getType() {
        return MqType.KAFKA;
    }

    @Override
    public Set<Capability> getCapabilities() {
        return EnumSet.of(
                Capability.TOPICS,
                Capability.CONSUMER_GROUPS,
                Capability.PEEK_MESSAGES,
                Capability.LIVE_CONSUME,
                Capability.PUBLISH,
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
        try (AdminClient admin = AdminClient.create(buildCommonProps(config))) {
            DescribeClusterResult cluster = admin.describeCluster();
            String clusterId = cluster.clusterId().get(6, TimeUnit.SECONDS);
            int nodes = cluster.nodes().get(6, TimeUnit.SECONDS).size();
            long latency = System.currentTimeMillis() - start;
            return TestConnectionResult.ok(latency, "连接 Kafka 集群成功 (Nodes: " + nodes + ")", "Cluster: " + clusterId);
        } catch (Exception e) {
            return TestConnectionResult.fail(System.currentTimeMillis() - start, e.getMessage());
        }
    }

    @Override
    public MqSession connect(ConnectionConfig config) throws Exception {
        Properties props = buildCommonProps(config);
        AdminClient admin = AdminClient.create(props);
        admin.describeCluster().clusterId().get(6, TimeUnit.SECONDS);

        Properties prodProps = new Properties();
        prodProps.putAll(props);
        prodProps.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        prodProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class.getName());
        KafkaProducer<String, byte[]> producer = new KafkaProducer<>(prodProps);

        MqSession session = new MqSession(UUID.randomUUID().toString(), config);
        session.setAttribute("admin", admin);
        session.setAttribute("producer", producer);
        session.setCloseCallback(() -> {
            try { producer.close(Duration.ofSeconds(2)); } catch (Exception ignored) {}
            try { admin.close(Duration.ofSeconds(2)); } catch (Exception ignored) {}
        });
        return session;
    }

    @Override
    public void disconnect(MqSession session) {
        session.closeQuietly();
    }

    @Override
    public List<ResourceSummary> listResources(MqSession session, String resourceType, String keyword) throws Exception {
        AdminClient admin = session.getAttribute("admin");
        boolean includeInternal = session.getConfig().extraBool("showInternalTopics", false);
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        Set<String> names = admin.listTopics(new ListTopicsOptions().listInternal(includeInternal))
                .names().get(8, TimeUnit.SECONDS);
        List<String> filtered = names.stream()
                .filter(n -> kw.isEmpty() || n.toLowerCase(Locale.ROOT).contains(kw))
                .sorted()
                .toList();

        if (filtered.isEmpty()) return List.of();
        Map<String, TopicDescription> descMap = admin.describeTopics(filtered).allTopicNames().get(8, TimeUnit.SECONDS);

        List<TopicPartition> allTps = new ArrayList<>();
        for (TopicDescription td : descMap.values()) {
            td.partitions().forEach(p -> allTps.add(new TopicPartition(td.name(), p.partition())));
        }
        Map<TopicPartition, Long> earliest = new HashMap<>();
        Map<TopicPartition, Long> latest = new HashMap<>();
        try (KafkaConsumer<String, byte[]> consumer = newConsumer(session.getConfig())) {
            consumer.beginningOffsets(allTps, Duration.ofSeconds(5)).forEach(earliest::put);
            consumer.endOffsets(allTps, Duration.ofSeconds(5)).forEach(latest::put);
        }

        List<ResourceSummary> result = new ArrayList<>();
        for (String name : filtered) {
            TopicDescription td = descMap.get(name);
            ResourceSummary rs = new ResourceSummary(name, "TOPIC");
            rs.setPartitionCount(td.partitions().size());
            long total = 0;
            for (var p : td.partitions()) {
                TopicPartition tp = new TopicPartition(name, p.partition());
                total += Math.max(0L, latest.getOrDefault(tp, 0L) - earliest.getOrDefault(tp, 0L));
            }
            rs.setMessageCount(total);
            rs.setStatus(td.isInternal() ? "internal" : "active");
            result.add(rs);
        }
        return result;
    }

    @Override
    public ResourceDetail getResourceDetail(MqSession session, String resourceType, String name) throws Exception {
        AdminClient admin = session.getAttribute("admin");
        TopicDescription td = admin.describeTopics(List.of(name)).allTopicNames().get(8, TimeUnit.SECONDS).get(name);
        List<TopicPartition> tps = td.partitions().stream().map(p -> new TopicPartition(name, p.partition())).toList();

        Map<TopicPartition, Long> earliest;
        Map<TopicPartition, Long> latest;
        try (KafkaConsumer<String, byte[]> consumer = newConsumer(session.getConfig())) {
            earliest = consumer.beginningOffsets(tps, Duration.ofSeconds(5));
            latest = consumer.endOffsets(tps, Duration.ofSeconds(5));
        }

        ResourceDetail detail = new ResourceDetail();
        detail.setName(name);
        detail.setResourceType("TOPIC");
        long total = 0;
        for (var p : td.partitions()) {
            TopicPartition tp = new TopicPartition(name, p.partition());
            long beg = earliest.getOrDefault(tp, 0L);
            long end = latest.getOrDefault(tp, 0L);
            total += Math.max(0L, end - beg);
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("partition", p.partition());
            pm.put("leader", p.leader() != null ? p.leader().id() : -1);
            pm.put("replicas", p.replicas().size());
            pm.put("isr", p.isr().size());
            pm.put("beginningOffset", beg);
            pm.put("endOffset", end);
            pm.put("messageCount", Math.max(0L, end - beg));
            detail.getPartitions().add(pm);
        }
        detail.setMessageCount(total);
        detail.setConsumerGroups(listConsumerGroups(session, name));
        return detail;
    }

    @Override
    public List<ConsumerGroupInfo> listConsumerGroups(MqSession session, String topic) throws Exception {
        AdminClient admin = session.getAttribute("admin");
        Collection<ConsumerGroupListing> listings = admin.listConsumerGroups().all().get(8, TimeUnit.SECONDS);
        List<String> groupIds = listings.stream().map(ConsumerGroupListing::groupId).sorted().toList();
        if (groupIds.isEmpty()) return List.of();

        Map<String, ConsumerGroupDescription> descMap = admin.describeConsumerGroups(groupIds).all().get(8, TimeUnit.SECONDS);
        List<ConsumerGroupInfo> result = new ArrayList<>();

        try (KafkaConsumer<String, byte[]> consumer = newConsumer(session.getConfig())) {
            for (String gid : groupIds) {
                Map<TopicPartition, OffsetAndMetadata> offsets = admin.listConsumerGroupOffsets(gid)
                        .partitionsToOffsetAndMetadata().get(5, TimeUnit.SECONDS);
                if (topic != null && !topic.isBlank()) {
                    boolean matchesTopic = offsets.keySet().stream().anyMatch(tp -> tp.topic().equals(topic));
                    if (!matchesTopic) continue;
                }
                List<TopicPartition> tps = offsets.keySet().stream()
                        .filter(tp -> topic == null || topic.isBlank() || tp.topic().equals(topic))
                        .toList();
                Map<TopicPartition, Long> endOffsets = tps.isEmpty() ? Map.of() : consumer.endOffsets(tps, Duration.ofSeconds(5));

                ConsumerGroupInfo info = new ConsumerGroupInfo();
                info.setGroupId(gid);
                ConsumerGroupDescription desc = descMap.get(gid);
                info.setState(desc != null ? desc.state().toString() : "UNKNOWN");
                info.setMemberCount(desc != null ? desc.members().size() : 0);
                long totalLag = 0;
                for (TopicPartition tp : tps) {
                    long committed = offsets.get(tp).offset();
                    long end = endOffsets.getOrDefault(tp, committed);
                    long lag = Math.max(0L, end - committed);
                    totalLag += lag;
                    Map<String, Object> po = new LinkedHashMap<>();
                    po.put("topic", tp.topic());
                    po.put("partition", tp.partition());
                    po.put("currentOffset", committed);
                    po.put("endOffset", end);
                    po.put("lag", lag);
                    info.getPartitionOffsets().add(po);
                }
                info.setTotalLag(totalLag);
                result.add(info);
            }
        }
        return result;
    }

    @Override
    public String publishMessage(MqSession session, PublishRequest request) throws Exception {
        KafkaProducer<String, byte[]> producer = session.getAttribute("producer");
        byte[] value = (request.getPayload() != null ? request.getPayload() : "").getBytes(StandardCharsets.UTF_8);
        ProducerRecord<String, byte[]> record = new ProducerRecord<>(
                request.getDestination(),
                request.getPartition(),
                request.getKey(),
                value
        );
        if (request.getHeaders() != null) {
            request.getHeaders().forEach((k, v) ->
                    record.headers().add(k, (v != null ? v : "").getBytes(StandardCharsets.UTF_8)));
        }
        RecordMetadata meta = producer.send(record).get(10, TimeUnit.SECONDS);
        return meta.topic() + "-" + meta.partition() + "@" + meta.offset();
    }

    @Override
    public List<MqMessage> peekMessages(MqSession session, PeekRequest request) throws Exception {
        int limit = Math.max(1, Math.min(request.getLimit(), 200));
        String topic = request.getDestination();
        List<MqMessage> messages = new ArrayList<>();

        try (KafkaConsumer<String, byte[]> consumer = newConsumer(session.getConfig())) {
            List<TopicPartition> tps;
            if (request.getPartition() != null) {
                tps = List.of(new TopicPartition(topic, request.getPartition()));
            } else {
                tps = consumer.partitionsFor(topic, Duration.ofSeconds(5)).stream()
                        .map(p -> new TopicPartition(topic, p.partition()))
                        .toList();
            }
            if (tps.isEmpty()) return List.of();
            consumer.assign(tps);

            Map<TopicPartition, Long> beginning = consumer.beginningOffsets(tps, Duration.ofSeconds(5));
            Map<TopicPartition, Long> end = consumer.endOffsets(tps, Duration.ofSeconds(5));
            int perPart = Math.max(1, (int) Math.ceil((double) limit / tps.size()));

            for (TopicPartition tp : tps) {
                long beg = beginning.getOrDefault(tp, 0L);
                long endOff = end.getOrDefault(tp, 0L);
                if ("EARLIEST".equalsIgnoreCase(request.getStartFrom())) {
                    consumer.seek(tp, beg);
                } else if ("OFFSET".equalsIgnoreCase(request.getStartFrom()) && request.getOffset() != null) {
                    consumer.seek(tp, Math.max(beg, Math.min(request.getOffset(), endOff)));
                } else {
                    consumer.seek(tp, Math.max(beg, endOff - perPart));
                }
            }

            long deadline = System.currentTimeMillis() + 2500;
            while (messages.size() < limit && System.currentTimeMillis() < deadline) {
                ConsumerRecords<String, byte[]> records = consumer.poll(Duration.ofMillis(300));
                if (records.isEmpty()) break;
                for (ConsumerRecord<String, byte[]> rec : records) {
                    messages.add(mapRecord(rec));
                    if (messages.size() >= limit) break;
                }
            }
        }
        messages.sort(Comparator.comparingLong(MqMessage::getTimestamp).reversed());
        return messages;
    }

    @Override
    public List<MqMessage> searchMessages(MqSession session, SearchRequest request) throws Exception {
        PeekRequest peek = new PeekRequest();
        peek.setDestination(request.getDestination());
        peek.setLimit(Math.max(request.getLimit() * 3, 150));
        peek.setStartFrom("LATEST");
        List<MqMessage> raw = peekMessages(session, peek);
        List<MqMessage> filtered = new ArrayList<>();
        for (MqMessage m : raw) {
            if (AdapterUtils.matchesSearch(m, request)) {
                filtered.add(m);
                if (filtered.size() >= request.getLimit()) break;
            }
        }
        return filtered;
    }

    @Override
    public AutoCloseable startLiveConsume(MqSession session, ConsumeRequest request, Consumer<MqMessage> onMessage, Consumer<Throwable> onError) throws Exception {
        AtomicBoolean running = new AtomicBoolean(true);
        KafkaConsumer<String, byte[]> consumer = newConsumer(session.getConfig());
        String topic = request.getDestination();
        List<TopicPartition> tps = consumer.partitionsFor(topic, Duration.ofSeconds(5)).stream()
                .map(p -> new TopicPartition(topic, p.partition()))
                .toList();
        consumer.assign(tps);
        if ("EARLIEST".equalsIgnoreCase(request.getStartFrom())) {
            consumer.seekToBeginning(tps);
        } else {
            consumer.seekToEnd(tps);
        }

        Thread thread = new Thread(() -> {
            try {
                while (running.get()) {
                    ConsumerRecords<String, byte[]> records = consumer.poll(Duration.ofMillis(400));
                    for (ConsumerRecord<String, byte[]> rec : records) {
                        onMessage.accept(mapRecord(rec));
                    }
                }
            } catch (Exception e) {
                if (running.get()) {
                    onError.accept(e);
                }
            } finally {
                try { consumer.close(); } catch (Exception ignored) {}
            }
        }, "kafka-live-" + topic);
        thread.setDaemon(true);
        thread.start();

        return () -> {
            running.set(false);
            consumer.wakeup();
        };
    }

    @Override
    public void createResource(MqSession session, CreateResourceRequest request) throws Exception {
        AdminClient admin = session.getAttribute("admin");
        int partitions = request.getPartitions() != null ? request.getPartitions() : 3;
        short rf = request.getReplicationFactor() != null ? request.getReplicationFactor().shortValue() : 1;
        admin.createTopics(List.of(new NewTopic(request.getName(), partitions, rf))).all().get(8, TimeUnit.SECONDS);
    }

    @Override
    public void deleteResource(MqSession session, String resourceType, String name) throws Exception {
        AdminClient admin = session.getAttribute("admin");
        admin.deleteTopics(List.of(name)).all().get(8, TimeUnit.SECONDS);
    }

    @Override
    public void resetOffset(MqSession session, ResetOffsetRequest request) throws Exception {
        AdminClient admin = session.getAttribute("admin");
        String topic = request.getTopic();
        String group = request.getConsumerGroup();
        TopicDescription td = admin.describeTopics(List.of(topic)).allTopicNames().get(8, TimeUnit.SECONDS).get(topic);
        List<TopicPartition> tps = td.partitions().stream()
                .filter(p -> request.getPartition() == null || p.partition() == request.getPartition())
                .map(p -> new TopicPartition(topic, p.partition()))
                .toList();

        Map<TopicPartition, OffsetAndMetadata> targetOffsets = new HashMap<>();
        try (KafkaConsumer<String, byte[]> consumer = newConsumer(session.getConfig())) {
            if ("EARLIEST".equalsIgnoreCase(request.getStrategy())) {
                consumer.beginningOffsets(tps, Duration.ofSeconds(5))
                        .forEach((tp, off) -> targetOffsets.put(tp, new OffsetAndMetadata(off)));
            } else if ("TIMESTAMP".equalsIgnoreCase(request.getStrategy()) && request.getTimestampMs() != null) {
                Map<TopicPartition, Long> tsMap = new HashMap<>();
                tps.forEach(tp -> tsMap.put(tp, request.getTimestampMs()));
                Map<TopicPartition, OffsetAndTimestamp> found = consumer.offsetsForTimes(tsMap, Duration.ofSeconds(5));
                Map<TopicPartition, Long> ends = consumer.endOffsets(tps, Duration.ofSeconds(5));
                for (TopicPartition tp : tps) {
                    OffsetAndTimestamp oat = found.get(tp);
                    targetOffsets.put(tp, new OffsetAndMetadata(oat != null ? oat.offset() : ends.getOrDefault(tp, 0L)));
                }
            } else if ("OFFSET".equalsIgnoreCase(request.getStrategy()) && request.getOffset() != null) {
                tps.forEach(tp -> targetOffsets.put(tp, new OffsetAndMetadata(request.getOffset())));
            } else {
                consumer.endOffsets(tps, Duration.ofSeconds(5))
                        .forEach((tp, off) -> targetOffsets.put(tp, new OffsetAndMetadata(off)));
            }
        }
        admin.alterConsumerGroupOffsets(group, targetOffsets).all().get(8, TimeUnit.SECONDS);
    }

    @Override
    public List<MqMessage> listDlqMessages(MqSession session, DlqListRequest request) throws Exception {
        PeekRequest peek = new PeekRequest();
        peek.setDestination(request.getDlqName());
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

    private Properties buildCommonProps(ConnectionConfig cfg) {
        Properties props = new Properties();
        String bootstrap = cfg.extraStr("bootstrapServers", "");
        if (bootstrap.isBlank()) {
            int port = cfg.getPort() != null ? cfg.getPort() : 9092;
            bootstrap = cfg.getHost() + ":" + port;
        }
        props.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        props.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, 5000);
        props.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, 8000);

        String saslMech = cfg.extraStr("saslMechanism", "");
        boolean useSasl = !saslMech.isBlank() && !"NONE".equalsIgnoreCase(saslMech);
        if (cfg.isTlsEnabled() && useSasl) {
            props.put("security.protocol", "SASL_SSL");
        } else if (cfg.isTlsEnabled()) {
            props.put("security.protocol", "SSL");
        } else if (useSasl) {
            props.put("security.protocol", "SASL_PLAINTEXT");
        }

        if (useSasl) {
            props.put("sasl.mechanism", saslMech);
            String user = cfg.getUsername() != null ? cfg.getUsername() : "";
            String pass = cfg.getPassword() != null ? cfg.getPassword() : "";
            String jaasModule = "PLAIN".equalsIgnoreCase(saslMech)
                    ? "org.apache.kafka.common.security.plain.PlainLoginModule"
                    : "org.apache.kafka.common.security.scram.ScramLoginModule";
            props.put("sasl.jaas.config", jaasModule + " required username=\"" + user + "\" password=\"" + pass + "\";");
        }
        if (cfg.isTlsEnabled() && cfg.isTlsSkipVerify()) {
            props.put("ssl.endpoint.identification.algorithm", "");
        }
        return props;
    }

    private KafkaConsumer<String, byte[]> newConsumer(ConnectionConfig cfg) {
        Properties props = buildCommonProps(cfg);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class.getName());
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 100);
        return new KafkaConsumer<>(props);
    }

    private MqMessage mapRecord(ConsumerRecord<String, byte[]> rec) {
        MqMessage msg = new MqMessage();
        msg.setId(rec.topic() + "-" + rec.partition() + "@" + rec.offset());
        msg.setDestination(rec.topic());
        msg.setPartition(rec.partition());
        msg.setOffset(rec.offset());
        msg.setKey(rec.key());
        msg.setTimestamp(rec.timestamp());
        byte[] val = rec.value();
        String fmt = AdapterUtils.detectPayloadFormat(val);
        msg.setPayloadFormat(fmt);
        msg.setPayload(AdapterUtils.bytesToDisplay(val, fmt));
        Map<String, String> headers = new LinkedHashMap<>();
        for (Header h : rec.headers()) {
            headers.put(h.key(), h.value() != null ? new String(h.value(), StandardCharsets.UTF_8) : "");
        }
        msg.setHeaders(headers);
        return msg;
    }
}
