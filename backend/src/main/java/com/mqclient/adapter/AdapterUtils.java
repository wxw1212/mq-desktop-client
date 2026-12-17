package com.mqclient.adapter;

import com.mqclient.model.ConnectionConfig;
import com.mqclient.model.MqMessage;
import com.mqclient.model.SearchRequest;

import javax.net.ssl.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.Locale;

public final class AdapterUtils {
    private AdapterUtils() {}

    public static String detectPayloadFormat(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return "text";
        }
        String text = new String(bytes, StandardCharsets.UTF_8).trim();
        if ((text.startsWith("{") && text.endsWith("}")) || (text.startsWith("[") && text.endsWith("]"))) {
            return "json";
        }
        // Check if mostly printable UTF-8
        int nonPrintable = 0;
        int checkLen = Math.min(bytes.length, 256);
        for (int i = 0; i < checkLen; i++) {
            int b = bytes[i] & 0xFF;
            if (b < 0x09 || (b > 0x0D && b < 0x20)) {
                nonPrintable++;
            }
        }
        if (nonPrintable > checkLen * 0.15) {
            return "hex";
        }
        return "text";
    }

    public static String bytesToDisplay(byte[] bytes, String format) {
        if (bytes == null) return "";
        if ("hex".equals(format)) {
            return HexFormat.ofDelimiter(" ").formatHex(bytes);
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static boolean matchesSearch(MqMessage msg, SearchRequest req) {
        if (req == null) return true;
        if (req.getMessageId() != null && !req.getMessageId().isBlank()) {
            if (msg.getId() == null || !msg.getId().contains(req.getMessageId().trim())) {
                return false;
            }
        }
        if (req.getKey() != null && !req.getKey().isBlank()) {
            if (msg.getKey() == null || !msg.getKey().contains(req.getKey().trim())) {
                return false;
            }
        }
        if (req.getTag() != null && !req.getTag().isBlank()) {
            if (msg.getTag() == null || !msg.getTag().equalsIgnoreCase(req.getTag().trim())) {
                return false;
            }
        }
        if (req.getStartTimeMs() != null && msg.getTimestamp() > 0 && msg.getTimestamp() < req.getStartTimeMs()) {
            return false;
        }
        if (req.getEndTimeMs() != null && msg.getTimestamp() > 0 && msg.getTimestamp() > req.getEndTimeMs()) {
            return false;
        }
        if (req.getKeyword() != null && !req.getKeyword().isBlank()) {
            String kw = req.getKeyword().toLowerCase(Locale.ROOT);
            String payload = msg.getPayload() != null ? msg.getPayload().toLowerCase(Locale.ROOT) : "";
            String headers = msg.getHeaders() != null ? msg.getHeaders().toString().toLowerCase(Locale.ROOT) : "";
            String key = msg.getKey() != null ? msg.getKey().toLowerCase(Locale.ROOT) : "";
            return payload.contains(kw) || headers.contains(kw) || key.contains(kw);
        }
        return true;
    }

    public static SSLContext createSslContext(ConnectionConfig config) throws Exception {
        SSLContext sslContext = SSLContext.getInstance("TLS");
        if (config.isTlsSkipVerify()) {
            TrustManager[] trustAll = new TrustManager[]{
                new X509TrustManager() {
                    @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                    @Override public void checkClientTrusted(X509Certificate[] certs, String authType) {}
                    @Override public void checkServerTrusted(X509Certificate[] certs, String authType) {}
                }
            };
            sslContext.init(null, trustAll, new SecureRandom());
        } else {
            sslContext.init(null, null, new SecureRandom());
        }
        return sslContext;
    }
}
