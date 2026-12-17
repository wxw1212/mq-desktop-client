package com.mqclient.adapter.rabbitmq;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mqclient.adapter.AdapterUtils;
import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.model.*;
import com.rabbitmq.client.*;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

@Component
public class RabbitMqAdapter implements MqAdapter {
    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public MqType getType() {
        return MqType.RABBITMQ;
    }

    @Override
    public Set<Capability> getCapabilities() {
        return EnumSet.of(
                Capability.QUEUES,
                Capability.EXCHANGES,
                Capability.BINDINGS,
                Capability.PEEK_MESSAGES,
                Capability.LIVE_CONSUME,
                Capability.PUBLISH,
                Capability.DELAY_MESSAGE,
                Capability.SEARCH_MESSAGES,
                Capability.CREATE_RESOURCE,
                Capability.DELETE_RESOURCE,
                Capability.PURGE_RESOURCE,
                Capability.DLQ_MANAGEMENT
        );
    }

    @Override
    public TestConnectionResult testConnection(ConnectionConfig config) {
        long start = System.currentTimeMillis();
        try (Connection conn = buildFactory(config).newConnection("mq-client-test")) {
            long latency = System.currentTimeMillis() - start;
            String version = Optional.ofNullable(conn.getServerProperties().get("version"))
                    .map(Object::toString).orElse("AMQP 0-9-1");
            return TestConnectionResult.ok(latency, "连接 RabbitMQ 成功", version);
        } catch (Exception e) {
            return TestConnectionResult.fail(System.currentTimeMillis() - start, e.getMessage());
        }
    }

    @Override
    public MqSession connect(ConnectionConfig config) throws Exception {
        Connection conn = buildFactory(config).newConnection("mq-client-" + UUID.randomUUID());
        Channel channel = conn.createChannel();
        MqSession session = new MqSession(UUID.randomUUID().toString(), config);
        session.setAttribute("conn", conn);
        session.setAttribute("channel", channel);
        session.setAttribute("http", HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        session.setCloseCallback(() -> {
            try { if (channel.isOpen()) channel.close(); } catch (Exception ignored) {}
            try { if (conn.isOpen()) conn.close(); } catch (Exception ignored) {}
        });
        return session;
    }

    @Override
    public void disconnect(MqSession session) {
        session.closeQuietly();
    }

    @Override
    public List<ResourceSummary> listResources(MqSession session, String resourceType, String keyword) throws Exception {
        ConnectionConfig cfg = session.getConfig();
        String vhost = encodeVhost(cfg.extraStr("vhost", "/"));
        List<ResourceSummary> results = new ArrayList<>();
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        if (resourceType == null || resourceType.isBlank() || "QUEUE".equalsIgnoreCase(resourceType)) {
            List<Map<String, Object>> queues = mgmtGetList(session, "/api/queues/" + vhost);
            for (Map<String, Object> q : queues) {
                String name = String.valueOf(q.get("name"));
                if (!kw.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(kw)) continue;
                ResourceSummary rs = new ResourceSummary(name, "QUEUE");
                rs.setMessageCount(toLong(q.get("messages")));
                rs.setConsumerCount((int) toLong(q.get("consumers")));
                rs.setStatus(String.valueOf(q.getOrDefault("state", "running")));
                Map<String, Object> attrs = new LinkedHashMap<>();
                attrs.put("messagesReady", toLong(q.get("messages_ready")));
                attrs.put("messagesUnacked", toLong(q.get("messages_unacknowledged")));
                attrs.put("durable", q.get("durable"));
                attrs.put("autoDelete", q.get("auto_delete"));
                rs.setAttributes(attrs);
                results.add(rs);
            }
        }
        if (resourceType == null || resourceType.isBlank() || "EXCHANGE".equalsIgnoreCase(resourceType)) {
            List<Map<String, Object>> exchanges = mgmtGetList(session, "/api/exchanges/" + vhost);
            for (Map<String, Object> ex : exchanges) {
                String name = String.valueOf(ex.get("name"));
                if (name.isEmpty()) name = "(AMQP default)";
                if (!kw.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(kw)) continue;
                ResourceSummary rs = new ResourceSummary(name, "EXCHANGE");
                rs.setStatus(String.valueOf(ex.getOrDefault("type", "direct")));
                Map<String, Object> attrs = new LinkedHashMap<>();
                attrs.put("exchangeType", ex.get("type"));
                attrs.put("durable", ex.get("durable"));
                attrs.put("internal", ex.get("internal"));
                rs.setAttributes(attrs);
                results.add(rs);
            }
        }
        return results;
    }

    @Override
    public ResourceDetail getResourceDetail(MqSession session, String resourceType, String name) throws Exception {
        ConnectionConfig cfg = session.getConfig();
        String vhost = encodeVhost(cfg.extraStr("vhost", "/"));
        String encodedName = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        ResourceDetail detail = new ResourceDetail();
        detail.setName(name);
        detail.setResourceType(resourceType);

        if ("EXCHANGE".equalsIgnoreCase(resourceType)) {
            List<Map<String, Object>> bindings = mgmtGetList(session, "/api/exchanges/" + vhost + "/" + encodedName + "/bindings/source");
            detail.setBindings(bindings);
        } else {
            Map<String, Object> info = mgmtGetMap(session, "/api/queues/" + vhost + "/" + encodedName);
            detail.setMessageCount(toLong(info.get("messages")));
            detail.setConsumerCount((int) toLong(info.get("consumers")));
            detail.setConfig(info);
            List<Map<String, Object>> bindings = mgmtGetList(session, "/api/queues/" + vhost + "/" + encodedName + "/bindings");
            detail.setBindings(bindings);
        }
        return detail;
    }

    @Override
    public String publishMessage(MqSession session, PublishRequest request) throws Exception {
        Channel channel = session.getAttribute("channel");
        String exchange = "";
        String routingKey = request.getRoutingKey() != null ? request.getRoutingKey() : "";

        if ("EXCHANGE".equalsIgnoreCase(request.getResourceType())) {
            exchange = "(AMQP default)".equals(request.getDestination()) ? "" : request.getDestination();
        } else {
            routingKey = request.getDestination();
        }

        AMQP.BasicProperties.Builder props = new AMQP.BasicProperties.Builder()
                .deliveryMode(request.isPersistent() ? 2 : 1)
                .contentType("application/json");
        if (request.getHeaders() != null && !request.getHeaders().isEmpty()) {
            props.headers(new HashMap<>(request.getHeaders()));
        }
        if (request.getTtlMs() != null && request.getTtlMs() > 0) {
            props.expiration(String.valueOf(request.getTtlMs()));
        }
        String msgId = UUID.randomUUID().toString();
        props.messageId(msgId);
        props.timestamp(new Date());

        byte[] body = (request.getPayload() != null ? request.getPayload() : "").getBytes(StandardCharsets.UTF_8);
        synchronized (channel) {
            channel.basicPublish(exchange, routingKey, props.build(), body);
        }
        return msgId;
    }

    @Override
    public List<MqMessage> peekMessages(MqSession session, PeekRequest request) throws Exception {
        ConnectionConfig cfg = session.getConfig();
        String vhost = encodeVhost(cfg.extraStr("vhost", "/"));
        String queue = URLEncoder.encode(request.getDestination(), StandardCharsets.UTF_8).replace("+", "%20");
        int count = Math.max(1, Math.min(request.getLimit(), 200));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("count", count);
        body.put("ackmode", "ack_requeue_true");
        body.put("encoding", "auto");
        body.put("truncate", 50000);

        List<Map<String, Object>> rawList = mgmtPostList(session, "/api/queues/" + vhost + "/" + queue + "/get", body);
        List<MqMessage> result = new ArrayList<>();
        int idx = 0;
        for (Map<String, Object> raw : rawList) {
            result.add(mapMgmtMessage(raw, request.getDestination(), idx++));
        }
        return result;
    }

    @Override
    public List<MqMessage> searchMessages(MqSession session, SearchRequest request) throws Exception {
        PeekRequest peek = new PeekRequest();
        peek.setDestination(request.getDestination());
        peek.setLimit(Math.max(request.getLimit(), 100));
        List<MqMessage> all = peekMessages(session, peek);
        List<MqMessage> filtered = new ArrayList<>();
        for (MqMessage m : all) {
            if (AdapterUtils.matchesSearch(m, request)) {
                filtered.add(m);
            }
        }
        return filtered;
    }

    @Override
    public AutoCloseable startLiveConsume(MqSession session, ConsumeRequest request, Consumer<MqMessage> onMessage, Consumer<Throwable> onError) throws Exception {
        Connection conn = session.getAttribute("conn");
        Channel consumeChannel = conn.createChannel();
        String queue = request.getDestination();
        String consumerTag = consumeChannel.basicConsume(queue, false, new DefaultConsumer(consumeChannel) {
            @Override
            public void handleDelivery(String tag, Envelope envelope, AMQP.BasicProperties properties, byte[] body) throws IOException {
                try {
                    MqMessage msg = new MqMessage();
                    msg.setId(properties.getMessageId() != null ? properties.getMessageId() : String.valueOf(envelope.getDeliveryTag()));
                    msg.setDestination(queue);
                    msg.setRoutingKey(envelope.getRoutingKey());
                    msg.setRedelivered(envelope.isRedeliver());
                    String fmt = AdapterUtils.detectPayloadFormat(body);
                    msg.setPayloadFormat(fmt);
                    msg.setPayload(AdapterUtils.bytesToDisplay(body, fmt));
                    msg.setTimestamp(properties.getTimestamp() != null ? properties.getTimestamp().getTime() : System.currentTimeMillis());
                    if (properties.getHeaders() != null) {
                        Map<String, String> h = new LinkedHashMap<>();
                        properties.getHeaders().forEach((k, v) -> h.put(k, v != null ? v.toString() : ""));
                        msg.setHeaders(h);
                    }
                    onMessage.accept(msg);
                    consumeChannel.basicAck(envelope.getDeliveryTag(), false);
                } catch (Exception ex) {
                    onError.accept(ex);
                }
            }
        });
        return () -> {
            try { consumeChannel.basicCancel(consumerTag); } catch (Exception ignored) {}
            try { if (consumeChannel.isOpen()) consumeChannel.close(); } catch (Exception ignored) {}
        };
    }

    @Override
    public void createResource(MqSession session, CreateResourceRequest request) throws Exception {
        Channel channel = session.getAttribute("channel");
        synchronized (channel) {
            if ("EXCHANGE".equalsIgnoreCase(request.getResourceType())) {
                channel.exchangeDeclare(request.getName(), request.getExchangeType(), request.isDurable(), request.isAutoDelete(), null);
            } else {
                channel.queueDeclare(request.getName(), request.isDurable(), false, request.isAutoDelete(), request.getExtra());
            }
        }
    }

    @Override
    public void deleteResource(MqSession session, String resourceType, String name) throws Exception {
        Channel channel = session.getAttribute("channel");
        synchronized (channel) {
            if ("EXCHANGE".equalsIgnoreCase(resourceType)) {
                channel.exchangeDelete(name);
            } else {
                channel.queueDelete(name);
            }
        }
    }

    @Override
    public void purgeResource(MqSession session, String resourceType, String name) throws Exception {
        Channel channel = session.getAttribute("channel");
        synchronized (channel) {
            channel.queuePurge(name);
        }
    }

    @Override
    public void manageBinding(MqSession session, BindingRequest request) throws Exception {
        Channel channel = session.getAttribute("channel");
        String exchange = "(AMQP default)".equals(request.getSourceExchange()) ? "" : request.getSourceExchange();
        synchronized (channel) {
            if ("UNBIND".equalsIgnoreCase(request.getAction())) {
                channel.queueUnbind(request.getTargetQueue(), exchange, request.getRoutingKey(), request.getArguments());
            } else {
                channel.queueBind(request.getTargetQueue(), exchange, request.getRoutingKey(), request.getArguments());
            }
        }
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
        pub.setResourceType(request.getRoutingKey() != null && !request.getRoutingKey().isBlank() ? "EXCHANGE" : "QUEUE");
        pub.setRoutingKey(request.getRoutingKey());
        pub.setPayload(request.getPayload());
        pub.setHeaders(request.getHeaders());
        publishMessage(session, pub);
    }

    private ConnectionFactory buildFactory(ConnectionConfig config) throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(config.getHost());
        factory.setPort(config.getPort() != null ? config.getPort() : 5672);
        factory.setVirtualHost(config.extraStr("vhost", "/"));
        if (config.getUsername() != null && !config.getUsername().isBlank()) {
            factory.setUsername(config.getUsername());
        }
        if (config.getPassword() != null) {
            factory.setPassword(config.getPassword());
        }
        factory.setConnectionTimeout(6000);
        factory.setHandshakeTimeout(6000);
        if (config.isTlsEnabled()) {
            factory.useSslProtocol(AdapterUtils.createSslContext(config));
        }
        return factory;
    }

    private String mgmtBaseUrl(ConnectionConfig cfg) {
        int mgmtPort = cfg.extraInt("managementPort", 15672);
        String scheme = cfg.isTlsEnabled() && cfg.extraBool("mgmtTls", false) ? "https" : "http";
        return scheme + "://" + cfg.getHost() + ":" + mgmtPort;
    }

    private String basicAuthHeader(ConnectionConfig cfg) {
        String user = cfg.getUsername() != null ? cfg.getUsername() : "guest";
        String pass = cfg.getPassword() != null ? cfg.getPassword() : "guest";
        return "Basic " + Base64.getEncoder().encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8));
    }

    private List<Map<String, Object>> mgmtGetList(MqSession session, String path) throws Exception {
        HttpClient http = session.getAttribute("http");
        ConnectionConfig cfg = session.getConfig();
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(mgmtBaseUrl(cfg) + path))
                .header("Authorization", basicAuthHeader(cfg))
                .timeout(Duration.ofSeconds(8))
                .GET().build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 400) {
            throw new IllegalStateException("RabbitMQ Management API 错误 (" + resp.statusCode() + "): " + resp.body());
        }
        return mapper.readValue(resp.body(), new TypeReference<>() {});
    }

    private Map<String, Object> mgmtGetMap(MqSession session, String path) throws Exception {
        HttpClient http = session.getAttribute("http");
        ConnectionConfig cfg = session.getConfig();
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(mgmtBaseUrl(cfg) + path))
                .header("Authorization", basicAuthHeader(cfg))
                .timeout(Duration.ofSeconds(8))
                .GET().build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 400) {
            throw new IllegalStateException("RabbitMQ Management API 错误 (" + resp.statusCode() + "): " + resp.body());
        }
        return mapper.readValue(resp.body(), new TypeReference<>() {});
    }

    private List<Map<String, Object>> mgmtPostList(MqSession session, String path, Object payload) throws Exception {
        HttpClient http = session.getAttribute("http");
        ConnectionConfig cfg = session.getConfig();
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(mgmtBaseUrl(cfg) + path))
                .header("Authorization", basicAuthHeader(cfg))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(8))
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload)))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 400) {
            throw new IllegalStateException("RabbitMQ Management API 错误 (" + resp.statusCode() + "): " + resp.body());
        }
        return mapper.readValue(resp.body(), new TypeReference<>() {});
    }

    @SuppressWarnings("unchecked")
    private MqMessage mapMgmtMessage(Map<String, Object> raw, String queue, int index) {
        MqMessage msg = new MqMessage();
        String payload = raw.get("payload") != null ? raw.get("payload").toString() : "";
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        String fmt = AdapterUtils.detectPayloadFormat(bytes);
        msg.setPayload(payload);
        msg.setPayloadFormat(fmt);
        msg.setDestination(queue);
        msg.setRoutingKey(raw.get("routing_key") != null ? raw.get("routing_key").toString() : "");
        msg.setRedelivered(Boolean.TRUE.equals(raw.get("redelivered")));
        msg.setOffset((long) index);

        Map<String, String> headers = new LinkedHashMap<>();
        Object propsObj = raw.get("properties");
        if (propsObj instanceof Map<?, ?> props) {
            Object idObj = props.get("message_id");
            msg.setId(idObj != null ? idObj.toString() : "rmq-" + index);
            Object tsObj = props.get("timestamp");
            if (tsObj instanceof Number n) {
                msg.setTimestamp(n.longValue() * 1000L);
            }
            Object hObj = props.get("headers");
            if (hObj instanceof Map<?, ?> hMap) {
                hMap.forEach((k, v) -> headers.put(String.valueOf(k), v != null ? String.valueOf(v) : ""));
            }
        } else {
            msg.setId("rmq-" + index);
        }
        if (msg.getTimestamp() == 0) {
            msg.setTimestamp(System.currentTimeMillis());
        }
        msg.setHeaders(headers);
        return msg;
    }

    private String encodeVhost(String vhost) {
        return URLEncoder.encode(vhost, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private long toLong(Object val) {
        return val instanceof Number n ? n.longValue() : 0L;
    }
}
