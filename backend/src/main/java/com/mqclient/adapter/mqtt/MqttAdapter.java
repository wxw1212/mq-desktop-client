package com.mqclient.adapter.mqtt;

import com.mqclient.adapter.AdapterUtils;
import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.model.*;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import org.eclipse.paho.mqttv5.common.packet.UserProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@Component
public class MqttAdapter implements MqAdapter {
    private static final int MAX_HISTORY = 1000;

    @Override
    public MqType getType() {
        return MqType.MQTT;
    }

    @Override
    public Set<Capability> getCapabilities() {
        return EnumSet.of(
                Capability.TOPIC_TREE,
                Capability.PEEK_MESSAGES,
                Capability.LIVE_CONSUME,
                Capability.PUBLISH,
                Capability.SEARCH_MESSAGES
        );
    }

    @Override
    public TestConnectionResult testConnection(ConnectionConfig config) {
        long start = System.currentTimeMillis();
        String uri = buildBrokerUri(config);
        String clientId = config.extraStr("mqttClientId", "mq-test-" + UUID.randomUUID().toString().substring(0, 8));
        try {
            if ("5".equals(config.extraStr("mqttVersion", "3"))) {
                var client = new org.eclipse.paho.mqttv5.client.MqttClient(uri, clientId, new org.eclipse.paho.mqttv5.client.persist.MemoryPersistence());
                try {
                    client.connect(buildV5Options(config));
                    client.disconnect();
                } finally {
                    try { client.close(); } catch (Exception ignored) {}
                }
            } else {
                try (MqttClient client = new MqttClient(uri, clientId, new MemoryPersistence())) {
                    client.connect(buildV3Options(config));
                    client.disconnect();
                }
            }
            return TestConnectionResult.ok(System.currentTimeMillis() - start, "连接 MQTT Broker 成功", "MQTT v" + config.extraStr("mqttVersion", "3.1.1"));
        } catch (Exception e) {
            return TestConnectionResult.fail(System.currentTimeMillis() - start, e.getMessage());
        }
    }

    @Override
    public MqSession connect(ConnectionConfig config) throws Exception {
        String uri = buildBrokerUri(config);
        String clientId = config.extraStr("mqttClientId", "mq-client-" + UUID.randomUUID().toString().substring(0, 8));
        boolean isV5 = "5".equals(config.extraStr("mqttVersion", "3"));

        MqSession session = new MqSession(UUID.randomUUID().toString(), config);
        Deque<MqMessage> history = new ConcurrentLinkedDeque<>();
        Map<String, AtomicInteger> topicCounts = new ConcurrentHashMap<>();
        Set<Consumer<MqMessage>> listeners = ConcurrentHashMap.newKeySet();
        session.setAttribute("history", history);
        session.setAttribute("topicCounts", topicCounts);
        session.setAttribute("listeners", listeners);
        session.setAttribute("isV5", isV5);

        if (isV5) {
            var client = new org.eclipse.paho.mqttv5.client.MqttClient(uri, clientId, new org.eclipse.paho.mqttv5.client.persist.MemoryPersistence());
            client.setCallback(new MqttCallback() {
                @Override public void disconnected(MqttDisconnectResponse disconnectResponse) {}
                @Override public void mqttErrorOccurred(MqttException exception) {}
                @Override public void deliveryComplete(IMqttToken token) {}
                @Override public void connectComplete(boolean reconnect, String serverURI) {}
                @Override public void authPacketArrived(int reasonCode, MqttProperties properties) {}

                @Override
                public void messageArrived(String topic, org.eclipse.paho.mqttv5.common.MqttMessage message) {
                    Map<String, String> headers = new LinkedHashMap<>();
                    if (message.getProperties() != null && message.getProperties().getUserProperties() != null) {
                        for (UserProperty up : message.getProperties().getUserProperties()) {
                            headers.put(up.getKey(), up.getValue());
                        }
                    }
                    recordMessage(session, topic, message.getPayload(), message.getQos(), message.isRetained(), headers);
                }
            });
            client.connect(buildV5Options(config));
            session.setAttribute("v5Client", client);
            session.setCloseCallback(() -> {
                try { if (client.isConnected()) client.disconnectForcibly(1000, 1000); client.close(); } catch (Exception ignored) {}
            });
        } else {
            MqttClient client = new MqttClient(uri, clientId, new MemoryPersistence());
            client.setCallback(new MqttCallbackExtended() {
                @Override public void connectComplete(boolean reconnect, String serverURI) {}
                @Override public void connectionLost(Throwable cause) {}
                @Override public void deliveryComplete(IMqttDeliveryToken token) {}

                @Override
                public void messageArrived(String topic, org.eclipse.paho.client.mqttv3.MqttMessage message) {
                    recordMessage(session, topic, message.getPayload(), message.getQos(), message.isRetained(), Map.of());
                }
            });
            client.connect(buildV3Options(config));
            session.setAttribute("v3Client", client);
            session.setCloseCallback(() -> {
                try { if (client.isConnected()) client.disconnectForcibly(1000, 1000); client.close(); } catch (Exception ignored) {}
            });
        }
        return session;
    }

    @Override
    public void disconnect(MqSession session) {
        session.closeQuietly();
    }

    @Override
    public List<ResourceSummary> listResources(MqSession session, String resourceType, String keyword) {
        Map<String, AtomicInteger> topicCounts = session.getAttribute("topicCounts");
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<ResourceSummary> list = new ArrayList<>();
        topicCounts.entrySet().stream()
                .filter(e -> kw.isEmpty() || e.getKey().toLowerCase(Locale.ROOT).contains(kw))
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> {
                    ResourceSummary rs = new ResourceSummary(e.getKey(), "TOPIC_NODE");
                    rs.setMessageCount(e.getValue().get());
                    rs.setStatus("observed");
                    list.add(rs);
                });
        return list;
    }

    @Override
    public ResourceDetail getResourceDetail(MqSession session, String resourceType, String name) {
        Map<String, AtomicInteger> topicCounts = session.getAttribute("topicCounts");
        ResourceDetail detail = new ResourceDetail();
        detail.setName(name);
        detail.setResourceType("TOPIC_NODE");
        AtomicInteger cnt = topicCounts.get(name);
        detail.setMessageCount(cnt != null ? cnt.get() : 0);
        return detail;
    }

    @Override
    public String publishMessage(MqSession session, PublishRequest request) throws Exception {
        byte[] payload = (request.getPayload() != null ? request.getPayload() : "").getBytes(StandardCharsets.UTF_8);
        int qos = request.getQos() != null ? request.getQos() : 1;
        boolean retained = request.isRetained();

        if (Boolean.TRUE.equals(session.getAttribute("isV5"))) {
            org.eclipse.paho.mqttv5.client.MqttClient client = session.getAttribute("v5Client");
            var msg = new org.eclipse.paho.mqttv5.common.MqttMessage(payload);
            msg.setQos(qos);
            msg.setRetained(retained);
            if (request.getHeaders() != null && !request.getHeaders().isEmpty()) {
                MqttProperties props = new MqttProperties();
                List<UserProperty> ups = new ArrayList<>();
                request.getHeaders().forEach((k, v) -> ups.add(new UserProperty(k, v != null ? v : "")));
                props.setUserProperties(ups);
                msg.setProperties(props);
            }
            client.publish(request.getDestination(), msg);
        } else {
            MqttClient client = session.getAttribute("v3Client");
            org.eclipse.paho.client.mqttv3.MqttMessage msg = new org.eclipse.paho.client.mqttv3.MqttMessage(payload);
            msg.setQos(qos);
            msg.setRetained(retained);
            client.publish(request.getDestination(), msg);
        }
        return "mqtt-" + System.currentTimeMillis();
    }

    @Override
    public List<MqMessage> peekMessages(MqSession session, PeekRequest request) {
        Deque<MqMessage> history = session.getAttribute("history");
        String filter = request.getDestination();
        int limit = Math.max(1, Math.min(request.getLimit(), 200));
        List<MqMessage> result = new ArrayList<>();
        for (MqMessage m : history) {
            if (filter == null || filter.isBlank() || "#".equals(filter) || topicMatches(filter, m.getDestination())) {
                result.add(m);
                if (result.size() >= limit) break;
            }
        }
        return result;
    }

    @Override
    public List<MqMessage> searchMessages(MqSession session, SearchRequest request) {
        Deque<MqMessage> history = session.getAttribute("history");
        List<MqMessage> out = new ArrayList<>();
        for (MqMessage m : history) {
            if (AdapterUtils.matchesSearch(m, request)) {
                out.add(m);
                if (out.size() >= request.getLimit()) break;
            }
        }
        return out;
    }

    @Override
    public AutoCloseable startLiveConsume(MqSession session, ConsumeRequest request, Consumer<MqMessage> onMessage, Consumer<Throwable> onError) throws Exception {
        String topicFilter = request.getSubscriptionFilter() != null && !request.getSubscriptionFilter().isBlank()
                ? request.getSubscriptionFilter()
                : (request.getDestination() != null && !request.getDestination().isBlank() ? request.getDestination() : "#");
        int qos = request.getQos();
        Set<Consumer<MqMessage>> listeners = session.getAttribute("listeners");
        Consumer<MqMessage> listener = msg -> {
            if (topicMatches(topicFilter, msg.getDestination())) {
                onMessage.accept(msg);
            }
        };
        listeners.add(listener);

        if (Boolean.TRUE.equals(session.getAttribute("isV5"))) {
            org.eclipse.paho.mqttv5.client.MqttClient client = session.getAttribute("v5Client");
            client.subscribe(topicFilter, qos);
        } else {
            MqttClient client = session.getAttribute("v3Client");
            client.subscribe(topicFilter, qos);
        }
        return () -> listeners.remove(listener);
    }

    private void recordMessage(MqSession session, String topic, byte[] payload, int qos, boolean retained, Map<String, String> headers) {
        MqMessage msg = new MqMessage();
        msg.setId("mqtt-" + System.nanoTime());
        msg.setDestination(topic);
        msg.setQos(qos);
        msg.setRetained(retained);
        msg.setTimestamp(System.currentTimeMillis());
        msg.setHeaders(headers);
        String fmt = AdapterUtils.detectPayloadFormat(payload);
        msg.setPayloadFormat(fmt);
        msg.setPayload(AdapterUtils.bytesToDisplay(payload, fmt));

        Deque<MqMessage> history = session.getAttribute("history");
        history.addFirst(msg);
        while (history.size() > MAX_HISTORY) {
            history.removeLast();
        }
        Map<String, AtomicInteger> topicCounts = session.getAttribute("topicCounts");
        topicCounts.computeIfAbsent(topic, k -> new AtomicInteger()).incrementAndGet();

        Set<Consumer<MqMessage>> listeners = session.getAttribute("listeners");
        listeners.forEach(l -> {
            try { l.accept(msg); } catch (Exception ignored) {}
        });
    }

    private boolean topicMatches(String filter, String topic) {
        if ("#".equals(filter) || filter.equals(topic)) return true;
        String regex = "^" + filter.replace("+", "[^/]+").replace("/#", "(/.*)?").replace("#", ".*") + "$";
        return topic.matches(regex);
    }

    private String buildBrokerUri(ConnectionConfig cfg) {
        int port = cfg.getPort() != null ? cfg.getPort() : (cfg.isTlsEnabled() ? 8883 : 1883);
        String scheme = cfg.isTlsEnabled() ? "ssl" : "tcp";
        return scheme + "://" + cfg.getHost() + ":" + port;
    }

    private MqttConnectOptions buildV3Options(ConnectionConfig cfg) throws Exception {
        MqttConnectOptions opts = new MqttConnectOptions();
        opts.setConnectionTimeout(6);
        opts.setAutomaticReconnect(true);
        opts.setCleanSession(true);
        if (cfg.getUsername() != null && !cfg.getUsername().isBlank()) opts.setUserName(cfg.getUsername());
        if (cfg.getPassword() != null) opts.setPassword(cfg.getPassword().toCharArray());
        if (cfg.isTlsEnabled()) opts.setSocketFactory(AdapterUtils.createSslContext(cfg).getSocketFactory());
        return opts;
    }

    private MqttConnectionOptions buildV5Options(ConnectionConfig cfg) throws Exception {
        MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setConnectionTimeout(6);
        opts.setAutomaticReconnect(true);
        opts.setCleanStart(true);
        if (cfg.getUsername() != null && !cfg.getUsername().isBlank()) opts.setUserName(cfg.getUsername());
        if (cfg.getPassword() != null) opts.setPassword(cfg.getPassword().getBytes(StandardCharsets.UTF_8));
        if (cfg.isTlsEnabled()) opts.setSocketFactory(AdapterUtils.createSslContext(cfg).getSocketFactory());
        return opts;
    }
}
