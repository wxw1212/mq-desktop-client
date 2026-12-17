package com.mqclient.storage;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.mqclient.model.ConnectionConfig;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Service
public class ConnectionStore {
    private static final Set<String> SECRET_EXTRA_KEYS = Set.of("secretKey", "saslPassword", "tlsKeyPassword");

    private final CryptoService cryptoService;
    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    @Value("${mq.client.data-dir}")
    private String dataDir;

    private Path storePath;
    private final Map<String, ConnectionConfig> cache = new LinkedHashMap<>();

    public ConnectionStore(CryptoService cryptoService) {
        this.cryptoService = cryptoService;
    }

    @PostConstruct
    public void init() throws Exception {
        Path dir = Path.of(dataDir);
        Files.createDirectories(dir);
        this.storePath = dir.resolve("connections.json");
        loadFromDisk();
    }

    public List<ConnectionConfig> listAll(boolean maskSecrets) {
        lock.readLock().lock();
        try {
            List<ConnectionConfig> result = new ArrayList<>();
            for (ConnectionConfig cfg : cache.values()) {
                result.add(copy(cfg, false, maskSecrets));
            }
            return result;
        } finally {
            lock.readLock().unlock();
        }
    }

    public Optional<ConnectionConfig> findById(String id, boolean maskSecrets) {
        lock.readLock().lock();
        try {
            ConnectionConfig cfg = cache.get(id);
            return cfg == null ? Optional.empty() : Optional.of(copy(cfg, false, maskSecrets));
        } finally {
            lock.readLock().unlock();
        }
    }

    public ConnectionConfig save(ConnectionConfig input) {
        lock.writeLock().lock();
        try {
            long now = System.currentTimeMillis();
            ConnectionConfig toSave = copy(input, false, false);
            if (toSave.getId() == null || toSave.getId().isBlank()) {
                toSave.setId(UUID.randomUUID().toString());
                toSave.setCreatedAt(now);
            } else {
                ConnectionConfig existing = cache.get(toSave.getId());
                if (existing != null) {
                    toSave.setCreatedAt(existing.getCreatedAt() != null ? existing.getCreatedAt() : now);
                    // Preserve existing secrets if frontend sends masked placeholder
                    if ("******".equals(toSave.getPassword())) {
                        toSave.setPassword(existing.getPassword());
                    }
                    if (toSave.getExtra() != null && existing.getExtra() != null) {
                        for (String key : SECRET_EXTRA_KEYS) {
                            if ("******".equals(toSave.getExtra().get(key)) && existing.getExtra().containsKey(key)) {
                                toSave.getExtra().put(key, existing.getExtra().get(key));
                            }
                        }
                    }
                } else {
                    toSave.setCreatedAt(now);
                }
            }
            toSave.setUpdatedAt(now);
            cache.put(toSave.getId(), toSave);
            persistToDisk();
            return copy(toSave, false, true);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void delete(String id) {
        lock.writeLock().lock();
        try {
            cache.remove(id);
            persistToDisk();
        } finally {
            lock.writeLock().unlock();
        }
    }

    public List<ConnectionConfig> exportAll(boolean includeSecrets) {
        return listAll(!includeSecrets);
    }

    public List<ConnectionConfig> importAll(List<ConnectionConfig> configs) {
        List<ConnectionConfig> saved = new ArrayList<>();
        for (ConnectionConfig cfg : configs) {
            cfg.setId(null); // assign fresh IDs to avoid collisions
            saved.add(save(cfg));
        }
        return saved;
    }

    private void loadFromDisk() throws Exception {
        if (!Files.exists(storePath)) {
            return;
        }
        String json = Files.readString(storePath, StandardCharsets.UTF_8);
        if (json.isBlank()) {
            return;
        }
        List<ConnectionConfig> list = mapper.readValue(json, new TypeReference<>() {});
        cache.clear();
        for (ConnectionConfig cfg : list) {
            if (cfg.getPassword() != null) {
                cfg.setPassword(cryptoService.decrypt(cfg.getPassword()));
            }
            if (cfg.getExtra() != null) {
                for (String key : SECRET_EXTRA_KEYS) {
                    Object val = cfg.getExtra().get(key);
                    if (val instanceof String s && !s.isBlank()) {
                        cfg.getExtra().put(key, cryptoService.decrypt(s));
                    }
                }
            }
            cache.put(cfg.getId(), cfg);
        }
    }

    private void persistToDisk() {
        try {
            List<ConnectionConfig> encryptedList = new ArrayList<>();
            for (ConnectionConfig cfg : cache.values()) {
                encryptedList.add(copy(cfg, true, false));
            }
            String json = mapper.writeValueAsString(encryptedList);
            Files.writeString(storePath, json, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("保存连接配置失败", e);
        }
    }

    private ConnectionConfig copy(ConnectionConfig src, boolean encryptSecrets, boolean maskSecrets) {
        ConnectionConfig dst = new ConnectionConfig();
        dst.setId(src.getId());
        dst.setName(src.getName());
        dst.setType(src.getType());
        dst.setGroupName(src.getGroupName() != null && !src.getGroupName().isBlank() ? src.getGroupName() : "默认分组");
        dst.setEnv(src.getEnv() != null && !src.getEnv().isBlank() ? src.getEnv() : "dev");
        dst.setHost(src.getHost());
        dst.setPort(src.getPort());
        dst.setUsername(src.getUsername());
        dst.setTlsEnabled(src.isTlsEnabled());
        dst.setTlsSkipVerify(src.isTlsSkipVerify());
        dst.setTlsCaCert(src.getTlsCaCert());
        dst.setTlsClientCert(src.getTlsClientCert());
        dst.setTlsClientKey(src.getTlsClientKey());
        dst.setCreatedAt(src.getCreatedAt());
        dst.setUpdatedAt(src.getUpdatedAt());

        if (maskSecrets) {
            dst.setPassword(src.getPassword() != null && !src.getPassword().isEmpty() ? "******" : null);
        } else if (encryptSecrets) {
            dst.setPassword(cryptoService.encrypt(src.getPassword()));
        } else {
            dst.setPassword(src.getPassword());
        }

        Map<String, Object> extraCopy = new HashMap<>();
        if (src.getExtra() != null) {
            extraCopy.putAll(src.getExtra());
            for (String key : SECRET_EXTRA_KEYS) {
                Object val = extraCopy.get(key);
                if (val instanceof String s && !s.isEmpty()) {
                    if (maskSecrets) {
                        extraCopy.put(key, "******");
                    } else if (encryptSecrets) {
                        extraCopy.put(key, cryptoService.encrypt(s));
                    }
                }
            }
        }
        dst.setExtra(extraCopy);
        return dst;
    }
}
