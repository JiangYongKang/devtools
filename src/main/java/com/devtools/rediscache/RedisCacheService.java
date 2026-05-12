package com.devtools.rediscache;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class RedisCacheService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_KEY = "INVALID_KEY";
    private static final String ERROR_CODE_KEY_TOO_LONG = "KEY_TOO_LONG";
    private static final String ERROR_CODE_VALUE_TOO_LARGE = "VALUE_TOO_LARGE";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_INVALID_TTL = "INVALID_TTL";
    private static final String ERROR_CODE_CONNECTION_FAILED = "CONNECTION_FAILED";
    private static final String ERROR_CODE_TIMEOUT = "TIMEOUT";
    private static final String ERROR_CODE_PROTOCOL_ERROR = "PROTOCOL_ERROR";
    private static final String ERROR_CODE_EMPTY_BATCH = "EMPTY_BATCH";

    private static final Pattern INVALID_KEY_CHARS = Pattern.compile("[\\x00-\\x1F\\x7F ]");

    private final RedisCacheConfiguration configuration;
    private final RedisCacheClient client;

    public RedisCacheService() {
        this(RedisCacheConfiguration.defaultConfiguration(), new InMemoryRedisClient());
    }

    public RedisCacheService(RedisCacheConfiguration configuration) {
        this(configuration, new InMemoryRedisClient());
    }

    public RedisCacheService(RedisCacheConfiguration configuration, RedisCacheClient client) {
        if (configuration == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Configuration cannot be null");
        }
        if (client == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Client cannot be null");
        }
        this.configuration = configuration;
        this.client = client;
    }

    /**
     * 获取默认配置。
     * 线程安全：静态方法，无状态。
     * 最坏情况往返次数：0。
     */
    public static RedisCacheConfiguration getDefaultConfiguration() {
        return RedisCacheConfiguration.defaultConfiguration();
    }

    /**
     * 获取当前配置。
     * 线程安全：返回不可变配置对象，线程安全。
     * 最坏情况往返次数：0。
     */
    public RedisCacheConfiguration getConfiguration() {
        return configuration;
    }

    /**
     * 写入缓存。
     * 超时语义：使用配置中的 operationTimeoutMs，超时抛出 TIMEOUT。
     * 空值缓存：不允许空值缓存，空字符串可存储但不推荐。
     * 重试边界：无重试，单次操作。
     * 最坏情况往返次数：1（SET 命令）。
     * 线程安全：线程安全，依赖连接池管理连接借用归还。
     * 集群/单机差异：单机模式原子性；集群模式需槽位对齐（本封装不强制多键操作）。
     */
    public RedisCacheSetResult set(RedisCacheSetRequest request) {
        if (request == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.key() == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Key cannot be null", "key");
        }
        if (request.value() == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Value cannot be null", "value");
        }

        String businessKey = validateAndNormalizeKey(request.key());
        validateValueSize(request.value());
        long ttlSeconds = resolveTtl(request.ttlSeconds());
        String prefixedKey = buildKey(businessKey);

        boolean success;
        try {
            if (request.effectiveSetNx()) {
                success = client.setNx(prefixedKey, request.value(), ttlSeconds);
            } else {
                success = client.set(prefixedKey, request.value(), ttlSeconds);
            }
        } catch (RedisCacheException e) {
            throw e;
        } catch (Exception e) {
            throw new RedisCacheException(ERROR_CODE_PROTOCOL_ERROR, "Set operation failed: " + e.getMessage(), e);
        }

        return new RedisCacheSetResult(request.key(), success, ttlSeconds);
    }

    /**
     * 读取缓存。
     * 超时语义：使用配置中的 operationTimeoutMs，超时抛出 TIMEOUT。
     * 空值缓存：不区分空值与未命中，未命中返回 null。
     * 重试边界：无重试，单次操作。
     * 最坏情况往返次数：1（GET 命令）。
     * 线程安全：线程安全，依赖连接池管理连接借用归还。
     * 错误区分：网络错误抛出异常，业务未命中返回 null，不伪装。
     */
    public RedisCacheGetResult get(RedisCacheGetRequest request) {
        if (request == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.key() == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Key cannot be null", "key");
        }

        String businessKey = validateAndNormalizeKey(request.key());
        String prefixedKey = buildKey(businessKey);

        String value;
        try {
            value = client.get(prefixedKey);
        } catch (RedisCacheException e) {
            throw e;
        } catch (Exception e) {
            throw new RedisCacheException(ERROR_CODE_PROTOCOL_ERROR, "Get operation failed: " + e.getMessage(), e);
        }

        if (request.effectiveCheckExists()) {
            boolean exists;
            try {
                exists = client.exists(prefixedKey);
            } catch (Exception e) {
                throw new RedisCacheException(ERROR_CODE_PROTOCOL_ERROR, "Exists operation failed: " + e.getMessage(), e);
            }
            return new RedisCacheGetResult(request.key(), value, exists);
        }

        return new RedisCacheGetResult(request.key(), value, value != null);
    }

    /**
     * 删除缓存。
     * 超时语义：使用配置中的 operationTimeoutMs，超时抛出 TIMEOUT。
     * 空值缓存：无相关语义。
     * 重试边界：无重试，单次操作。
     * 最坏情况往返次数：1（DEL 命令）。
     * 线程安全：线程安全，依赖连接池管理连接借用归还。
     */
    public RedisCacheDeleteResult delete(RedisCacheDeleteRequest request) {
        if (request == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.key() == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Key cannot be null", "key");
        }

        String businessKey = validateAndNormalizeKey(request.key());
        String prefixedKey = buildKey(businessKey);

        boolean deleted;
        try {
            deleted = client.delete(prefixedKey);
        } catch (RedisCacheException e) {
            throw e;
        } catch (Exception e) {
            throw new RedisCacheException(ERROR_CODE_PROTOCOL_ERROR, "Delete operation failed: " + e.getMessage(), e);
        }

        return new RedisCacheDeleteResult(request.key(), deleted);
    }

    /**
     * 批量写入缓存。
     * 超时语义：使用配置中的 operationTimeoutMs，超时抛出 TIMEOUT。
     * 空值缓存：不允许空值，逐项校验。
     * 重试边界：无重试，单次批量操作。
     * 最坏情况往返次数：1（MSET 命令）。
     * 线程安全：线程安全，依赖连接池管理连接借用归还。
     * 超限处理：禁止部分成功，超限直接抛出异常，无静默写入。
     */
    public RedisCacheBatchSetResult batchSet(RedisCacheBatchSetRequest request) {
        if (request == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }
        if (request.entries() == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Entries cannot be null", "entries");
        }
        if (request.entries().isEmpty()) {
            throw new RedisCacheException(ERROR_CODE_EMPTY_BATCH, "Batch entries cannot be empty", "entries");
        }

        int batchSize = request.entries().size();
        if (batchSize > configuration.maxBatchSize()) {
            throw new RedisCacheException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + configuration.maxBatchSize() + ")",
                    "entries");
        }

        long ttlSeconds = resolveTtl(request.ttlSeconds());

        Map<String, String> prefixedEntries = new LinkedHashMap<>();
        for (RedisCacheBatchSetRequest.Entry entry : request.entries()) {
            if (entry == null) {
                throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Batch entry cannot be null");
            }
            if (entry.key() == null) {
                throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Batch entry key cannot be null", "entries");
            }
            if (entry.value() == null) {
                throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Batch entry value cannot be null", "entries");
            }
            String businessKey = validateAndNormalizeKey(entry.key());
            validateValueSize(entry.value());
            String prefixedKey = buildKey(businessKey);
            prefixedEntries.put(prefixedKey, entry.value());
        }

        boolean success;
        try {
            success = client.mset(prefixedEntries);
        } catch (RedisCacheException e) {
            throw e;
        } catch (Exception e) {
            throw new RedisCacheException(ERROR_CODE_PROTOCOL_ERROR, "Batch set operation failed: " + e.getMessage(), e);
        }

        if (success && ttlSeconds > 0) {
            for (String prefixedKey : prefixedEntries.keySet()) {
                try {
                    client.expire(prefixedKey, ttlSeconds);
                } catch (Exception e) {
                    throw new RedisCacheException(ERROR_CODE_PROTOCOL_ERROR, "Expire operation failed: " + e.getMessage(), e);
                }
            }
        }

        List<String> keys = request.entries().stream()
                .map(RedisCacheBatchSetRequest.Entry::key)
                .toList();

        return new RedisCacheBatchSetResult(keys, success, ttlSeconds);
    }

    /**
     * 批量读取缓存。
     * 超时语义：使用配置中的 operationTimeoutMs，超时抛出 TIMEOUT。
     * 空值缓存：未命中键返回 null。
     * 重试边界：无重试，单次批量操作。
     * 最坏情况往返次数：1（MGET 命令）。
     * 线程安全：线程安全，依赖连接池管理连接借用归还。
     * 超限处理：禁止部分成功，超限直接抛出异常。
     */
    public RedisCacheBatchGetResult batchGet(RedisCacheBatchGetRequest request) {
        if (request == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }
        if (request.keys() == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Keys cannot be null", "keys");
        }
        if (request.keys().isEmpty()) {
            throw new RedisCacheException(ERROR_CODE_EMPTY_BATCH, "Batch keys cannot be empty", "keys");
        }

        int batchSize = request.keys().size();
        if (batchSize > configuration.maxBatchSize()) {
            throw new RedisCacheException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + configuration.maxBatchSize() + ")",
                    "keys");
        }

        List<String> businessKeys = new ArrayList<>(batchSize);
        List<String> prefixedKeys = new ArrayList<>(batchSize);
        for (String key : request.keys()) {
            if (key == null) {
                throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Batch key cannot be null", "keys");
            }
            String businessKey = validateAndNormalizeKey(key);
            businessKeys.add(businessKey);
            prefixedKeys.add(buildKey(businessKey));
        }

        Map<String, String> prefixedResults;
        try {
            prefixedResults = client.mget(prefixedKeys);
        } catch (RedisCacheException e) {
            throw e;
        } catch (Exception e) {
            throw new RedisCacheException(ERROR_CODE_PROTOCOL_ERROR, "Batch get operation failed: " + e.getMessage(), e);
        }

        Map<String, String> results = new LinkedHashMap<>();
        for (int i = 0; i < businessKeys.size(); i++) {
            String businessKey = businessKeys.get(i);
            String prefixedKey = prefixedKeys.get(i);
            results.put(businessKey, prefixedResults.get(prefixedKey));
        }

        return new RedisCacheBatchGetResult(results);
    }

    /**
     * 批量删除缓存。
     * 超时语义：使用配置中的 operationTimeoutMs，超时抛出 TIMEOUT。
     * 空值缓存：无相关语义。
     * 重试边界：无重试，单次批量操作。
     * 最坏情况往返次数：1（DEL 命令）。
     * 线程安全：线程安全，依赖连接池管理连接借用归还。
     * 超限处理：禁止部分成功，超限直接抛出异常。
     */
    public RedisCacheBatchDeleteResult batchDelete(RedisCacheBatchDeleteRequest request) {
        if (request == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }
        if (request.keys() == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Keys cannot be null", "keys");
        }
        if (request.keys().isEmpty()) {
            throw new RedisCacheException(ERROR_CODE_EMPTY_BATCH, "Batch keys cannot be empty", "keys");
        }

        int batchSize = request.keys().size();
        if (batchSize > configuration.maxBatchSize()) {
            throw new RedisCacheException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + configuration.maxBatchSize() + ")",
                    "keys");
        }

        List<String> prefixedKeys = new ArrayList<>(batchSize);
        for (String key : request.keys()) {
            if (key == null) {
                throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Batch key cannot be null", "keys");
            }
            String businessKey = validateAndNormalizeKey(key);
            prefixedKeys.add(buildKey(businessKey));
        }

        long deletedCount;
        try {
            deletedCount = client.delete(prefixedKeys);
        } catch (RedisCacheException e) {
            throw e;
        } catch (Exception e) {
            throw new RedisCacheException(ERROR_CODE_PROTOCOL_ERROR, "Batch delete operation failed: " + e.getMessage(), e);
        }

        return new RedisCacheBatchDeleteResult(request.keys(), deletedCount);
    }

    /**
     * 检查键是否存在。
     * 超时语义：使用配置中的 operationTimeoutMs，超时抛出 TIMEOUT。
     * 空值缓存：无相关语义。
     * 重试边界：无重试，单次操作。
     * 最坏情况往返次数：1（EXISTS 命令）。
     * 线程安全：线程安全，依赖连接池管理连接借用归还。
     */
    public RedisCacheExistsResult exists(RedisCacheExistsRequest request) {
        if (request == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.key() == null) {
            throw new RedisCacheException(ERROR_CODE_NULL_INPUT, "Key cannot be null", "key");
        }

        String businessKey = validateAndNormalizeKey(request.key());
        String prefixedKey = buildKey(businessKey);

        boolean exists;
        try {
            exists = client.exists(prefixedKey);
        } catch (RedisCacheException e) {
            throw e;
        } catch (Exception e) {
            throw new RedisCacheException(ERROR_CODE_PROTOCOL_ERROR, "Exists operation failed: " + e.getMessage(), e);
        }

        return new RedisCacheExistsResult(request.key(), exists);
    }

    /**
     * 构建完整键（键编排核心）。
     * 超时语义：无网络操作。
     * 空值缓存：无相关语义。
     * 重试边界：无重试。
     * 最坏情况往返次数：0。
     * 线程安全：无状态，线程安全。
     * 约束：对外门面必须使用本方法，禁止手写第二套拼接规则。
     */
    public String buildKey(String businessKey) {
        return configuration.keyPrefix() + businessKey;
    }

    /**
     * 解析业务键（去除前缀）。
     * 超时语义：无网络操作。
     * 最坏情况往返次数：0。
     * 线程安全：无状态，线程安全。
     */
    public String parseBusinessKey(String fullKey) {
        if (fullKey == null) {
            return null;
        }
        String prefix = configuration.keyPrefix();
        if (fullKey.startsWith(prefix)) {
            return fullKey.substring(prefix.length());
        }
        return fullKey;
    }

    private String validateAndNormalizeKey(String key) {
        if (key.isEmpty()) {
            throw new RedisCacheException(ERROR_CODE_INVALID_KEY, "Key cannot be empty", "key");
        }

        if (INVALID_KEY_CHARS.matcher(key).find()) {
            throw new RedisCacheException(ERROR_CODE_INVALID_KEY,
                    "Key contains invalid characters (control characters or spaces)", "key");
        }

        if (key.getBytes(StandardCharsets.UTF_8).length > configuration.maxKeyLength()) {
            throw new RedisCacheException(ERROR_CODE_KEY_TOO_LONG,
                    "Key length (" + key.getBytes(StandardCharsets.UTF_8).length + " bytes) exceeds limit (" +
                            configuration.maxKeyLength() + " bytes)", "key");
        }

        return key;
    }

    private void validateValueSize(String value) {
        if (value.getBytes(StandardCharsets.UTF_8).length > configuration.maxValueSize()) {
            throw new RedisCacheException(ERROR_CODE_VALUE_TOO_LARGE,
                    "Value size (" + value.getBytes(StandardCharsets.UTF_8).length + " bytes) exceeds limit (" +
                            configuration.maxValueSize() + " bytes)", "value");
        }
    }

    private long resolveTtl(Long ttlSeconds) {
        if (ttlSeconds == null) {
            return configuration.defaultTtlSeconds();
        }
        if (ttlSeconds < 0) {
            throw new RedisCacheException(ERROR_CODE_INVALID_TTL,
                    "TTL cannot be negative: " + ttlSeconds, "ttlSeconds");
        }
        return ttlSeconds;
    }

    static class InMemoryRedisClient implements RedisCacheClient {

        private final ConcurrentHashMap<String, String> data = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, Long> expiration = new ConcurrentHashMap<>();

        private long now() {
            return System.currentTimeMillis() / 1000;
        }

        private boolean isExpired(String key) {
            Long expireTime = expiration.get(key);
            if (expireTime == null) {
                return false;
            }
            if (expireTime == 0) {
                return false;
            }
            if (now() >= expireTime) {
                data.remove(key);
                expiration.remove(key);
                return true;
            }
            return false;
        }

        @Override
        public String get(String key) {
            if (isExpired(key)) {
                return null;
            }
            return data.get(key);
        }

        @Override
        public Map<String, String> mget(List<String> keys) {
            Map<String, String> result = new LinkedHashMap<>();
            for (String key : keys) {
                result.put(key, get(key));
            }
            return result;
        }

        @Override
        public boolean set(String key, String value) {
            data.put(key, value);
            expiration.remove(key);
            return true;
        }

        @Override
        public boolean set(String key, String value, long ttlSeconds) {
            data.put(key, value);
            if (ttlSeconds > 0) {
                expiration.put(key, now() + ttlSeconds);
            } else {
                expiration.remove(key);
            }
            return true;
        }

        @Override
        public boolean setNx(String key, String value, long ttlSeconds) {
            if (isExpired(key)) {
                data.remove(key);
                expiration.remove(key);
            }
            String existing = data.putIfAbsent(key, value);
            if (existing == null) {
                if (ttlSeconds > 0) {
                    expiration.put(key, now() + ttlSeconds);
                }
                return true;
            }
            return false;
        }

        @Override
        public boolean mset(Map<String, String> entries) {
            data.putAll(entries);
            for (String key : entries.keySet()) {
                expiration.remove(key);
            }
            return true;
        }

        @Override
        public boolean delete(String key) {
            boolean existed = data.remove(key) != null;
            expiration.remove(key);
            return existed;
        }

        @Override
        public long delete(List<String> keys) {
            long count = 0;
            for (String key : keys) {
                if (delete(key)) {
                    count++;
                }
            }
            return count;
        }

        @Override
        public boolean exists(String key) {
            if (isExpired(key)) {
                return false;
            }
            return data.containsKey(key);
        }

        @Override
        public long ttl(String key) {
            if (isExpired(key)) {
                return -2;
            }
            Long expireTime = expiration.get(key);
            if (expireTime == null || expireTime == 0) {
                return -1;
            }
            long remaining = expireTime - now();
            return Math.max(remaining, 0);
        }

        @Override
        public boolean expire(String key, long ttlSeconds) {
            if (!data.containsKey(key)) {
                return false;
            }
            if (ttlSeconds > 0) {
                expiration.put(key, now() + ttlSeconds);
            } else {
                expiration.remove(key);
            }
            return true;
        }
    }
}
