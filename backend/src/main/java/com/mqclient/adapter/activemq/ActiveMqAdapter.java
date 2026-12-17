package com.mqclient.adapter.activemq;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mqclient.adapter.AdapterUtils;
import com.mqclient.adapter.MqAdapter;
import com.mqclient.adapter.MqSession;
import com.mqclient.model.*;
import jakarta.jms.*;
import jakarta.jms.Queue;
import org.apache.activemq.ActiveMQConnection;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.apache.activemq.advisory.DestinationSource;
import org.apache.activemq.command.ActiveMQQueue;
import org.apache.activemq.command.ActiveMQTopic;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

@Component
public class ActiveMqAdapter implements MqAdapter {
    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public MqType getType() {
        return MqType.ACTIVEMQ;
    }

    @Override
    public Set<Capability> getCapabilities() {
        return EnumSet.of(
                Capability.QUEUES,
                Capability.TOPICS,
                Capability.PEEK_MESSAGES,
                Capability.LIVE_CONSUME,
                Capability.PUBLISH,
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
        try (Connection conn = createConnectionFactory(config).createConnection()) {
            conn.start();
            String provider = conn.getMetaData().getJMSProviderName() + " " + conn.getMetaData().getProviderVersion();
            return TestConnectionResult.ok(System.currentTimeMillis() - start, "连接 ActiveMQ 成功", provider);
        } catch (Exception e) {
            return TestConnectionResult.fail(System.currentTimeMillis() - start, e.getMessage());
        }
    }

    @Override
    public MqSession connect(ConnectionConfig config) throws Exception {
        ConnectionFactory factory = createConnectionFactory(config);
        Connection conn = factory.createConnection();
        conn.start();
        Session jmsSession = conn.createSession(false, Session.AUTO_ACKNOWLEDGE);

        MqSession session = new MqSession(UUID.randomUUID().toString(), config);
        session.setAttribute("factory", factory);
        session.setAttribute("conn", conn);
        session.setAttribute("jmsSession", jmsSession);
        session.setAttribute("http", HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        session.setCloseCallback(() -> {
            try { jmsSession.close(); } catch (Exception ignored) {}
            try { conn.close(); } catch (Exception ignored) {}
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
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        String jolokiaUrl = cfg.extraStr("jolokiaUrl", "");

        if (!jolokiaUrl.isBlank()) {
            return listViaJolokia(session, jolokiaUrl, resourceType, kw);
        }

        // Classic fallback via DestinationSource
        Connection conn = session.getAttribute("conn");
        List<ResourceSummary> list = new ArrayList<>();
        if (conn instanceof ActiveMQConnection amqConn) {
            DestinationSource ds = amqConn.getDestinationSource();
            if (resourceType == null || resourceType.isBlank() || "QUEUE".equalsIgnoreCase(resourceType)) {
                for (ActiveMQQueue q : ds.getQueues()) {
                    if (!kw.isEmpty() && !q.getQueueName().toLowerCase(Locale.ROOT).contains(kw)) continue;
                    ResourceSummary rs = new ResourceSummary(q.getQueueName(), "QUEUE");
                    rs.setStatus("active");
                    list.add(rs);
                }
            }
            if (resourceType == null || resourceType.isBlank() || "TOPIC".equalsIgnoreCase(resourceType)) {
                for (ActiveMQTopic t : ds.getTopics()) {
                    if (!kw.isEmpty() && !t.getTopicName().toLowerCase(Locale.ROOT).contains(kw)) continue;
                    ResourceSummary rs = new ResourceSummary(t.getTopicName(), "TOPIC");
                    rs.setStatus("active");
                    list.add(rs);
                }
            }
        }
        return list;
    }

    @Override
    public ResourceDetail getResourceDetail(MqSession session, String resourceType, String name) throws Exception {
        ResourceDetail detail = new ResourceDetail();
        detail.setName(name);
        detail.setResourceType(resourceType);
        return detail;
    }

    @Override
    public String publishMessage(MqSession session, PublishRequest request) throws Exception {
        Session jmsSession = session.getAttribute("jmsSession");
        Destination dest = "TOPIC".equalsIgnoreCase(request.getResourceType())
                ? jmsSession.createTopic(request.getDestination())
                : jmsSession.createQueue(request.getDestination());

        try (MessageProducer producer = jmsSession.createProducer(dest)) {
            producer.setDeliveryMode(request.isPersistent() ? DeliveryMode.PERSISTENT : DeliveryMode.NON_PERSISTENT);
            if (request.getTtlMs() != null && request.getTtlMs() > 0) {
                producer.setTimeToLive(request.getTtlMs());
            }
            TextMessage msg = jmsSession.createTextMessage(request.getPayload() != null ? request.getPayload() : "");
            if (request.getHeaders() != null) {
                for (Map.Entry<String, String> e : request.getHeaders().entrySet()) {
                    msg.setStringProperty(e.getKey(), e.getValue());
                }
            }
            producer.send(msg);
            return msg.getJMSMessageID();
        }
    }

    @Override
    public List<MqMessage> peekMessages(MqSession session, PeekRequest request) throws Exception {
        Session jmsSession = session.getAttribute("jmsSession");
        Queue queue = jmsSession.createQueue(request.getDestination());
        int limit = Math.max(1, Math.min(request.getLimit(), 200));
        List<MqMessage> result = new ArrayList<>();
        try (QueueBrowser browser = jmsSession.createBrowser(queue)) {
            Enumeration<?> enumeration = browser.getEnumeration();
            while (enumeration.hasMoreElements() && result.size() < limit) {
                Object obj = enumeration.nextElement();
                if (obj instanceof Message jmsMsg) {
                    result.add(mapJmsMessage(jmsMsg, request.getDestination()));
                }
            }
        }
        return result;
    }

    @Override
    public List<MqMessage> searchMessages(MqSession session, SearchRequest request) throws Exception {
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
        Connection conn = session.getAttribute("conn");
        Session consumeSession = conn.createSession(false, Session.AUTO_ACKNOWLEDGE);
        Destination dest = "TOPIC".equalsIgnoreCase(request.getResourceType())
                ? consumeSession.createTopic(request.getDestination())
                : consumeSession.createQueue(request.getDestination());
        MessageConsumer consumer = consumeSession.createConsumer(dest);
        consumer.setMessageListener(message -> {
            try {
                onMessage.accept(mapJmsMessage(message, request.getDestination()));
            } catch (Exception e) {
                onError.accept(e);
            }
        });
        return () -> {
            try { consumer.close(); } catch (Exception ignored) {}
            try { consumeSession.close(); } catch (Exception ignored) {}
        };
    }

    @Override
    public void createResource(MqSession session, CreateResourceRequest request) throws Exception {
        Session jmsSession = session.getAttribute("jmsSession");
        if ("TOPIC".equalsIgnoreCase(request.getResourceType())) {
            jmsSession.createTopic(request.getName());
        } else {
            jmsSession.createQueue(request.getName());
        }
    }

    @Override
    public void deleteResource(MqSession session, String resourceType, String name) throws Exception {
        Connection conn = session.getAttribute("conn");
        if (conn instanceof ActiveMQConnection amqConn) {
            if ("TOPIC".equalsIgnoreCase(resourceType)) {
                amqConn.destroyDestination(new ActiveMQTopic(name));
            } else {
                amqConn.destroyDestination(new ActiveMQQueue(name));
            }
            return;
        }
        throw new UnsupportedOperationException("Artemis 删除资源请通过控制台或 Jolokia 操作");
    }

    @Override
    public void purgeResource(MqSession session, String resourceType, String name) throws Exception {
        Session jmsSession = session.getAttribute("jmsSession");
        Queue q = jmsSession.createQueue(name);
        try (MessageConsumer consumer = jmsSession.createConsumer(q)) {
            while (consumer.receiveNoWait() != null) {
                // drain
            }
        }
    }

    @Override
    public List<MqMessage> listDlqMessages(MqSession session, DlqListRequest request) throws Exception {
        String dlq = request.getDlqName() != null && !request.getDlqName().isBlank() ? request.getDlqName() : "ActiveMQ.DLQ";
        PeekRequest peek = new PeekRequest();
        peek.setDestination(dlq);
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

    private ConnectionFactory createConnectionFactory(ConnectionConfig cfg) {
        String mode = cfg.extraStr("activeMqMode", "CLASSIC");
        int port = cfg.getPort() != null ? cfg.getPort() : 61616;
        String brokerUrl = cfg.extraStr("brokerUrl", "");
        String user = cfg.getUsername();
        String pass = cfg.getPassword();

        if ("ARTEMIS".equalsIgnoreCase(mode)) {
            String url = !brokerUrl.isBlank() ? brokerUrl : "tcp://" + cfg.getHost() + ":" + port;
            return (user != null && !user.isBlank())
                    ? new org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory(url, user, pass)
                    : new org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory(url);
        }

        String url = !brokerUrl.isBlank() ? brokerUrl : (cfg.isTlsEnabled() ? "ssl://" : "tcp://") + cfg.getHost() + ":" + port;
        ActiveMQConnectionFactory factory = (user != null && !user.isBlank())
                ? new ActiveMQConnectionFactory(user, pass, url)
                : new ActiveMQConnectionFactory(url);
        factory.setConnectResponseTimeout(6000);
        return factory;
    }

    @SuppressWarnings("unchecked")
    private List<ResourceSummary> listViaJolokia(MqSession session, String jolokiaUrl, String resourceType, String kw) throws Exception {
        HttpClient http = session.getAttribute("http");
        ConnectionConfig cfg = session.getConfig();
        String base = jolokiaUrl.endsWith("/") ? jolokiaUrl.substring(0, jolokiaUrl.length() - 1) : jolokiaUrl;
        String mbean = "ARTEMIS".equalsIgnoreCase(cfg.extraStr("activeMqMode", "CLASSIC"))
                ? "org.apache.activemq.artemis:broker=*,component=addresses,address=*,subcomponent=queues,routing-type=*,queue=*"
                : "org.apache.activemq:type=Broker,brokerName=*,destinationType=Queue,destinationName=*";

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(base + "/read/" + mbean.replace(" ", "%20")))
                .header("Origin", "http://localhost")
                .timeout(Duration.ofSeconds(6))
                .GET();
        if (cfg.getUsername() != null && !cfg.getUsername().isBlank()) {
            String auth = Base64.getEncoder().encodeToString(
                    (cfg.getUsername() + ":" + (cfg.getPassword() != null ? cfg.getPassword() : "")).getBytes(StandardCharsets.UTF_8));
            reqBuilder.header("Authorization", "Basic " + auth);
        }
        HttpResponse<String> resp = http.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
        Map<String, Object> body = mapper.readValue(resp.body(), new TypeReference<>() {});
        Object valObj = body.get("value");
        List<ResourceSummary> list = new ArrayList<>();
        if (valObj instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> e : map.entrySet()) {
                String objName = String.valueOf(e.getKey());
                String qName = extractProp(objName, "queue");
                if (qName == null) qName = extractProp(objName, "destinationName");
                if (qName == null) continue;
                qName = qName.replace("\"", "");
                if (!kw.isEmpty() && !qName.toLowerCase(Locale.ROOT).contains(kw)) continue;
                ResourceSummary rs = new ResourceSummary(qName, "QUEUE");
                if (e.getValue() instanceof Map<?, ?> attrs) {
                    Object count = attrs.get("MessageCount");
                    if (count == null) count = attrs.get("QueueSize");
                    if (count instanceof Number n) rs.setMessageCount(n.longValue());
                    Object cc = attrs.get("ConsumerCount");
                    if (cc instanceof Number n) rs.setConsumerCount(n.intValue());
                }
                rs.setStatus("active");
                list.add(rs);
            }
        }
        return list;
    }

    private String extractProp(String objName, String key) {
        for (String part : objName.split(",")) {
            if (part.startsWith(key + "=")) {
                return part.substring(key.length() + 1);
            }
        }
        return null;
    }

    private MqMessage mapJmsMessage(Message jmsMsg, String dest) throws JMSException {
        MqMessage msg = new MqMessage();
        msg.setId(jmsMsg.getJMSMessageID());
        msg.setDestination(dest);
        msg.setTimestamp(jmsMsg.getJMSTimestamp());
        msg.setRedelivered(jmsMsg.getJMSRedelivered());

        byte[] bytes = new byte[0];
        if (jmsMsg instanceof TextMessage tm) {
            String text = tm.getText();
            bytes = text != null ? text.getBytes(StandardCharsets.UTF_8) : new byte[0];
        } else if (jmsMsg instanceof BytesMessage bm) {
            long len = bm.getBodyLength();
            if (len > 0 && len < 1024 * 1024) {
                bytes = new byte[(int) len];
                bm.readBytes(bytes);
            }
        }
        String fmt = AdapterUtils.detectPayloadFormat(bytes);
        msg.setPayloadFormat(fmt);
        msg.setPayload(AdapterUtils.bytesToDisplay(bytes, fmt));

        Map<String, String> headers = new LinkedHashMap<>();
        Enumeration<?> names = jmsMsg.getPropertyNames();
        while (names.hasMoreElements()) {
            String k = String.valueOf(names.nextElement());
            Object v = jmsMsg.getObjectProperty(k);
            headers.put(k, v != null ? v.toString() : "");
        }
        msg.setHeaders(headers);
        return msg;
    }
}
