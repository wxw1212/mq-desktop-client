package com.mqclient.adapter.redis;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mqclient.adapter.AdapterUtils;
import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.model.*;
import io.lettuce.core.*;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import io.lettuce.core.pubsub.RedisPubSubAdapter;
import io.lettuce.core.pubsub.StatefulRedisPubSubConnection;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

@Component
public class RedisAdapter implements MqAdapter {
    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public MqType getType() {
        return MqType.REDIS;
    }

    @Override
    public Set<Capability> getCapabilities() {
        return EnumSet.of(
                Capability.STREAMS,
                Capability.PUB_SUB,
                Capability.CONSUMER_GROUPS,
                Capability.PEEK_MESSAGES,
                Capability.LIVE_CONSUME,
                Capability.PUBLISH,
                Capability.SEARCH_MESSAGES,
                Capability.CREATE_RESOURCE,
                Capability.DELETE_RESOURCE,
                Capability.PURGE_RESOURCE,
                Capability.RESET_OFFSET
        );
    }

    @Override
    public TestConnectionResult testConnection(ConnectionConfig config) {
        long start = System.currentTimeMillis();
        RedisClient client = buildClient(config);
        try (StatefulRedisConnection<String, String> conn = client.connect()) {
            String pong = conn.sync().ping();
            long latency = System.currentTimeMillis() - start;
            return TestConnectionResult.ok(latency, "连接 Redis 成功 (" + pong + ")", "Redis");
        } catch (Exception e) {
            return TestConnectionResult.fail(System.currentTimeMillis() - start, e.getMessage());
        } finally {
            client.shutdown();
        }
    }

    @Override
    public MqSession connect(ConnectionConfig config) {
        RedisClient client = buildClient(config);
        StatefulRedisConnection<String, String> conn = client.connect();
        conn.sync().ping();
        MqSession session = new MqSession(UUID.randomUUID().toString(), config);
        session.setAttribute("client", client);
        session.setAttribute("conn", conn);
        session.setCloseCallback(() -> {
            try { conn.close(); } catch (Exception ignored) {}
            try { client.shutdown(); } catch (Exception ignored) {}
        });
        return session;
    }

    @Override
    public void disconnect(MqSession session) {
        session.closeQuietly();
    }

    @Override
    public List<ResourceSummary> listResources(MqSession session, String resourceType, String keyword) {
        StatefulRedisConnection<String, String> conn = session.getAttribute("conn");
        RedisCommands<String, String> cmd = conn.sync();
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<ResourceSummary> list = new ArrayList<>();

        if (resourceType == null || resourceType.isBlank() || "STREAM".equalsIgnoreCase(resourceType)) {
            ScanCursor cursor = ScanCursor.INITIAL;
            ScanArgs args = ScanArgs.Builder.limit(200);
            int rounds = 0;
            do {
                KeyScanCursor<String> res = cmd.scan(cursor, args);
                for (String key : res.getKeys()) {
                    if (!kw.isEmpty() && !key.toLowerCase(Locale.ROOT).contains(kw)) continue;
                    if ("stream".equalsIgnoreCase(cmd.type(key))) {
                        ResourceSummary rs = new ResourceSummary(key, "STREAM");
                        rs.setMessageCount(cmd.xlen(key));
                        try {
                            List<Object> groups = cmd.xinfoGroups(key);
                            rs.setConsumerCount(groups != null ? groups.size() : 0);
                        } catch (Exception ignored) {}
                        rs.setStatus("active");
                        list.add(rs);
                    }
                }
                cursor = res;
                rounds++;
            } while (!cursor.isFinished() && rounds < 20);
        }

        if (resourceType == null || resourceType.isBlank() || "PUBSUB".equalsIgnoreCase(resourceType)) {
            List<String> channels = cmd.pubsubChannels();
            for (String ch : channels) {
                if (!kw.isEmpty() && !ch.toLowerCase(Locale.ROOT).contains(kw)) continue;
                ResourceSummary rs = new ResourceSummary(ch, "PUBSUB");
                rs.setStatus("channel");
                list.add(rs);
            }
        }
        return list;
    }

    @Override
    public ResourceDetail getResourceDetail(MqSession session, String resourceType, String name) {
        StatefulRedisConnection<String, String> conn = session.getAttribute("conn");
        RedisCommands<String, String> cmd = conn.sync();
        ResourceDetail detail = new ResourceDetail();
        detail.setName(name);
        detail.setResourceType(resourceType);
        if ("STREAM".equalsIgnoreCase(resourceType)) {
            detail.setMessageCount(cmd.xlen(name));
            detail.setConsumerGroups(listConsumerGroups(session, name));
        }
        return detail;
    }

    @Override
    public List<ConsumerGroupInfo> listConsumerGroups(MqSession session, String topic) {
        if (topic == null || topic.isBlank()) return List.of();
        StatefulRedisConnection<String, String> conn = session.getAttribute("conn");
        RedisCommands<String, String> cmd = conn.sync();
        List<ConsumerGroupInfo> result = new ArrayList<>();
        try {
            List<Object> rawGroups = cmd.xinfoGroups(topic);
            for (Object obj : rawGroups) {
                if (obj instanceof List<?> pairs) {
                    ConsumerGroupInfo info = new ConsumerGroupInfo();
                    for (int i = 0; i + 1 < pairs.size(); i += 2) {
                        String k = String.valueOf(pairs.get(i));
                        Object v = pairs.get(i + 1);
                        if ("name".equals(k)) info.setGroupId(String.valueOf(v));
                        else if ("consumers".equals(k) && v instanceof Number n) info.setMemberCount(n.intValue());
                        else if ("pending".equals(k) && v instanceof Number n) info.setTotalLag(n.longValue());
                    }
                    info.setState("ACTIVE");
                    result.add(info);
                }
            }
        } catch (Exception ignored) {}
        return result;
    }

    @Override
    public String publishMessage(MqSession session, PublishRequest request) throws Exception {
        StatefulRedisConnection<String, String> conn = session.getAttribute("conn");
        RedisCommands<String, String> cmd = conn.sync();
        String payload = request.getPayload() != null ? request.getPayload() : "";
        if ("PUBSUB".equalsIgnoreCase(request.getResourceType())) {
            long receivers = cmd.publish(request.getDestination(), payload);
            return "receivers:" + receivers;
        }
        Map<String, String> body = new LinkedHashMap<>();
        try {
            if (payload.trim().startsWith("{")) {
                Map<String, Object> parsed = mapper.readValue(payload, new TypeReference<>() {});
                parsed.forEach((k, v) -> body.put(k, v != null ? String.valueOf(v) : ""));
            } else {
                body.put("payload", payload);
            }
        } catch (Exception e) {
            body.put("payload", payload);
        }
        if (request.getHeaders() != null) {
            body.putAll(request.getHeaders());
        }
        return cmd.xadd(request.getDestination(), body);
    }

    @Override
    public List<MqMessage> peekMessages(MqSession session, PeekRequest request) throws Exception {
        if ("PUBSUB".equalsIgnoreCase(request.getResourceType())) {
            return List.of();
        }
        StatefulRedisConnection<String, String> conn = session.getAttribute("conn");
        RedisCommands<String, String> cmd = conn.sync();
        int limit = Math.max(1, Math.min(request.getLimit(), 200));
        List<StreamMessage<String, String>> entries = "EARLIEST".equalsIgnoreCase(request.getStartFrom())
                ? cmd.xrange(request.getDestination(), Range.unbounded(), Limit.create(0, limit))
                : cmd.xrevrange(request.getDestination(), Range.unbounded(), Limit.create(0, limit));

        List<MqMessage> result = new ArrayList<>();
        for (StreamMessage<String, String> entry : entries) {
            result.add(mapStreamEntry(entry));
        }
        return result;
    }

    @Override
    public List<MqMessage> searchMessages(MqSession session, SearchRequest request) throws Exception {
        PeekRequest peek = new PeekRequest();
        peek.setDestination(request.getDestination());
        peek.setResourceType(request.getResourceType());
        peek.setLimit(Math.max(request.getLimit() * 2, 100));
        List<MqMessage> raw = peekMessages(session, peek);
        List<MqMessage> out = new ArrayList<>();
        for (MqMessage m : raw) {
            if (AdapterUtils.matchesSearch(m, request)) {
                out.add(m);
            }
        }
        return out;
    }

    @Override
    public AutoCloseable startLiveConsume(MqSession session, ConsumeRequest request, Consumer<MqMessage> onMessage, Consumer<Throwable> onError) {
        RedisClient client = session.getAttribute("client");
        if ("PUBSUB".equalsIgnoreCase(request.getResourceType())) {
            StatefulRedisPubSubConnection<String, String> pubSubConn = client.connectPubSub();
            pubSubConn.addListener(new RedisPubSubAdapter<>() {
                @Override
                public void message(String channel, String message) {
                    emitPubSub(channel, message, onMessage);
                }

                @Override
                public void message(String pattern, String channel, String message) {
                    emitPubSub(channel, message, onMessage);
                }
            });
            String target = request.getDestination();
            if (target.contains("*") || target.contains("?")) {
                pubSubConn.sync().psubscribe(target);
            } else {
                pubSubConn.sync().subscribe(target);
            }
            return pubSubConn::close;
        }

        // Stream live tail via XREAD BLOCK
        AtomicBoolean running = new AtomicBoolean(true);
        StatefulRedisConnection<String, String> tailConn = client.connect();
        Thread thread = new Thread(() -> {
            String lastId = "EARLIEST".equalsIgnoreCase(request.getStartFrom()) ? "0-0" : "$";
            try {
                while (running.get()) {
                    List<StreamMessage<String, String>> msgs = tailConn.sync().xread(
                            XReadArgs.Builder.block(Duration.ofMillis(1000)).count(50),
                            XReadArgs.StreamOffset.from(request.getDestination(), lastId)
                    );
                    if (msgs != null) {
                        for (StreamMessage<String, String> m : msgs) {
                            lastId = m.getId();
                            onMessage.accept(mapStreamEntry(m));
                        }
                    }
                }
            } catch (Exception e) {
                if (running.get()) onError.accept(e);
            } finally {
                try { tailConn.close(); } catch (Exception ignored) {}
            }
        }, "redis-stream-live");
        thread.setDaemon(true);
        thread.start();
        return () -> running.set(false);
    }

    @Override
    public void createResource(MqSession session, CreateResourceRequest request) {
        StatefulRedisConnection<String, String> conn = session.getAttribute("conn");
        RedisCommands<String, String> cmd = conn.sync();
        if (request.getGroupName() != null && !request.getGroupName().isBlank()) {
            cmd.xgroupCreate(XReadArgs.StreamOffset.from(request.getName(), "0-0"),
                    request.getGroupName(), XGroupCreateArgs.Builder.mkstream(true));
        } else {
            String id = cmd.xadd(request.getName(), Map.of("_init", "created"));
            cmd.xdel(request.getName(), id);
        }
    }

    @Override
    public void deleteResource(MqSession session, String resourceType, String name) {
        StatefulRedisConnection<String, String> conn = session.getAttribute("conn");
        conn.sync().del(name);
    }

    @Override
    public void purgeResource(MqSession session, String resourceType, String name) {
        StatefulRedisConnection<String, String> conn = session.getAttribute("conn");
        conn.sync().xtrim(name, 0);
    }

    @Override
    public void resetOffset(MqSession session, ResetOffsetRequest request) {
        StatefulRedisConnection<String, String> conn = session.getAttribute("conn");
        String id = request.getStreamId();
        if (id == null || id.isBlank()) {
            id = "EARLIEST".equalsIgnoreCase(request.getStrategy()) ? "0-0" : "$";
        }
        conn.sync().xgroupSetid(XReadArgs.StreamOffset.from(request.getTopic(), id), request.getConsumerGroup());
    }

    private void emitPubSub(String channel, String message, Consumer<MqMessage> onMessage) {
        MqMessage msg = new MqMessage();
        msg.setId("pubsub-" + System.currentTimeMillis());
        msg.setDestination(channel);
        msg.setTimestamp(System.currentTimeMillis());
        String fmt = AdapterUtils.detectPayloadFormat(message.getBytes());
        msg.setPayloadFormat(fmt);
        msg.setPayload(message);
        onMessage.accept(msg);
    }

    private MqMessage mapStreamEntry(StreamMessage<String, String> entry) throws Exception {
        MqMessage msg = new MqMessage();
        msg.setId(entry.getId());
        msg.setDestination(entry.getStream());
        msg.setPayload(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(entry.getBody()));
        msg.setPayloadFormat("json");
        try {
            String tsPart = entry.getId().split("-")[0];
            msg.setTimestamp(Long.parseLong(tsPart));
        } catch (Exception e) {
            msg.setTimestamp(System.currentTimeMillis());
        }
        return msg;
    }

    private RedisClient buildClient(ConnectionConfig cfg) {
        int port = cfg.getPort() != null ? cfg.getPort() : 6379;
        int db = cfg.extraInt("redisDb", 0);
        RedisURI.Builder builder = RedisURI.builder()
                .withHost(cfg.getHost())
                .withPort(port)
                .withDatabase(db)
                .withTimeout(Duration.ofSeconds(6));
        if (cfg.getPassword() != null && !cfg.getPassword().isEmpty()) {
            if (cfg.getUsername() != null && !cfg.getUsername().isBlank()) {
                builder.withAuthentication(cfg.getUsername(), cfg.getPassword().toCharArray());
            } else {
                builder.withPassword(cfg.getPassword().toCharArray());
            }
        }
        if (cfg.isTlsEnabled()) {
            builder.withSsl(true);
            if (cfg.isTlsSkipVerify()) {
                builder.withVerifyPeer(false);
            }
        }
        return RedisClient.create(builder.build());
    }
}
