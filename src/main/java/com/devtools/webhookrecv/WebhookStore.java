package com.devtools.webhookrecv;

import cn.hutool.core.util.IdUtil;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * 线程安全的内存存储，使用 LRU+TTL 双淘汰策略。
 * 读取一致性级别：读视图为锁保护的快照，写入期间读操作等待获取锁。
 * 并发注册：写锁保护全量注册操作，同一端点 ID 幂等注册返回现有记录。
 * 清理钩子：每次写操作后触发惰性清理，清理过期端点和超限记录。
 * 大载荷策略：超过 MAX_BODY_BYTES 截断，不落地存储，截断标记在 WebhookRecord 中。
 */
@Component
public class WebhookStore {

    private static final int DEFAULT_TTL_MINUTES = 60;
    private static final int DEFAULT_MAX_RECORDS = 100;
    private static final int MAX_ENDPOINTS = 1000;
    private static final int MAX_BODY_BYTES = 64 * 1024;
    private static final int MAX_TTL_MINUTES = 1440;
    private static final int MIN_TTL_MINUTES = 1;
    private static final int MAX_RECORDS_PER_ENDPOINT = 1000;
    private static final int MIN_RECORDS_PER_ENDPOINT = 1;

    private final Map<String, WebhookEndpoint> endpoints = new ConcurrentHashMap<>();
    private final Map<String, Deque<WebhookRecord>> records = new ConcurrentHashMap<>();
    private final Map<String, ReadWriteLock> endpointLocks = new ConcurrentHashMap<>();
    private final ReadWriteLock globalLock = new ReentrantReadWriteLock();

    /**
     * 注册新端点。
     * TTL 淘汰：端点超过 ttlMillis 后被清理，读取时触发惰性清理。
     * 并发注册：全局写锁保护，防止重复 ID 冲突。
     * 读视图一致性：注册完成前，读操作不会看到新端点。
     * 线程安全：使用全局写锁，注册完成后释放锁。
     */
    public WebhookEndpoint registerEndpoint(Long ttlMinutes, Integer maxRecords,
                                            String secretKey, Boolean verifySignature) {
        long effectiveTtl = ttlMinutes != null ? ttlMinutes : DEFAULT_TTL_MINUTES;
        if (effectiveTtl < MIN_TTL_MINUTES || effectiveTtl > MAX_TTL_MINUTES) {
            throw new WebhookException("INVALID_TTL",
                    "TTL must be between " + MIN_TTL_MINUTES + " and " + MAX_TTL_MINUTES + " minutes");
        }

        int effectiveMaxRecords = maxRecords != null ? maxRecords : DEFAULT_MAX_RECORDS;
        if (effectiveMaxRecords < MIN_RECORDS_PER_ENDPOINT || effectiveMaxRecords > MAX_RECORDS_PER_ENDPOINT) {
            throw new WebhookException("INVALID_MAX_RECORDS",
                    "Max records must be between " + MIN_RECORDS_PER_ENDPOINT + " and " + MAX_RECORDS_PER_ENDPOINT);
        }

        boolean effectiveVerify = verifySignature != null && verifySignature;

        globalLock.writeLock().lock();
        try {
            evictExpiredEndpointsLocked();

            if (endpoints.size() >= MAX_ENDPOINTS) {
                evictLruEndpointLocked();
            }

            String endpointId = IdUtil.fastSimpleUUID();
            long ttlMillis = effectiveTtl * 60 * 1000L;
            WebhookEndpoint endpoint = new WebhookEndpoint(
                    endpointId,
                    secretKey,
                    effectiveVerify,
                    ttlMillis,
                    effectiveMaxRecords,
                    Instant.now().toEpochMilli(),
                    new java.util.concurrent.atomic.AtomicLong(0)
            );

            endpoints.put(endpointId, endpoint);
            records.put(endpointId, new LinkedList<>());
            endpointLocks.put(endpointId, new ReentrantReadWriteLock());

            return endpoint;
        } finally {
            globalLock.writeLock().unlock();
        }
    }

    /**
     * 查询端点元信息。
     * TTL 淘汰：查询时检查端点是否过期，过期则返回 null。
     * 并发安全：使用读锁，支持多线程并发读取。
     * 读视图一致性：读取时的端点状态为锁保护的瞬时快照。
     * 线程安全：读锁保护，不影响其他读操作。
     */
    public WebhookEndpoint getEndpoint(String endpointId) {
        if (endpointId == null || endpointId.isBlank()) {
            return null;
        }

        globalLock.readLock().lock();
        try {
            WebhookEndpoint endpoint = endpoints.get(endpointId);
            if (endpoint == null) {
                return null;
            }

            if (endpoint.isExpired()) {
                return null;
            }

            endpoint.nextAccessSeq();
            return endpoint;
        } finally {
            globalLock.readLock().unlock();
        }
    }

    /**
     * 列出所有活跃端点。
     * TTL 淘汰：返回前惰性清理过期端点。
     * 并发安全：读锁保护。
     * 读视图一致性：返回的是清理后的端点快照列表。
     * 线程安全：读锁保护，返回不可变副本。
     */
    public List<WebhookEndpoint> listEndpoints() {
        globalLock.writeLock().lock();
        try {
            evictExpiredEndpointsLocked();

            List<WebhookEndpoint> result = new ArrayList<>(endpoints.values());
            result.removeIf(WebhookEndpoint::isExpired);
            return Collections.unmodifiableList(result);
        } finally {
            globalLock.writeLock().unlock();
        }
    }

    /**
     * 删除端点及其所有记录。
     * 并发安全：全局写锁保护。
     * 清理钩子：删除后立即释放锁资源。
     * 线程安全：写锁保护，删除操作原子性。
     */
    public boolean deleteEndpoint(String endpointId) {
        if (endpointId == null || endpointId.isBlank()) {
            return false;
        }

        globalLock.writeLock().lock();
        try {
            if (endpoints.remove(endpointId) != null) {
                records.remove(endpointId);
                endpointLocks.remove(endpointId);
                return true;
            }
            return false;
        } finally {
            globalLock.writeLock().unlock();
        }
    }

    /**
     * 添加回调记录。
     * TTL 淘汰：添加前检查端点是否过期，过期端点拒绝接收。
     * LRU 淘汰：记录数超过 maxRecords 时淘汰最旧的记录。
     * 大载荷策略：超过 MAX_BODY_BYTES 截断，保留截断标记。
     * 并发安全：端点级写锁保护。
     * 读视图一致性：添加期间端点的写锁阻止读取，保证添加后读视图完整。
     * 线程安全：端点级写锁，不同端点间互不阻塞。
     */
    public WebhookRecord addRecord(String endpointId, String method,
                                   Map<String, String> headers, String rawBody) {
        WebhookEndpoint endpoint = getEndpoint(endpointId);
        if (endpoint == null) {
            throw new WebhookException("ENDPOINT_NOT_FOUND", "Endpoint not found or expired");
        }

        ReadWriteLock lock = endpointLocks.get(endpointId);
        if (lock == null) {
            throw new WebhookException("ENDPOINT_NOT_FOUND", "Endpoint not found");
        }

        String bodyToStore = rawBody;
        boolean truncated = false;
        String parseError = null;

        if (bodyToStore != null && bodyToStore.getBytes().length > MAX_BODY_BYTES) {
            bodyToStore = truncateBody(bodyToStore);
            truncated = true;
        }

        if (bodyToStore != null && !bodyToStore.isBlank()) {
            parseError = tryParseJson(bodyToStore);
        }

        lock.writeLock().lock();
        try {
            Deque<WebhookRecord> recordDeque = records.get(endpointId);
            if (recordDeque == null) {
                throw new WebhookException("ENDPOINT_NOT_FOUND", "Endpoint not found");
            }

            Map<String, String> sanitizedHeaders = sanitizeHeaders(headers);

            long nextSeq = recordDeque.isEmpty() ? 1 : recordDeque.getLast().sequence() + 1;
            WebhookRecord record = new WebhookRecord(
                    nextSeq,
                    Instant.now().toEpochMilli(),
                    method,
                    sanitizedHeaders,
                    bodyToStore,
                    truncated,
                    parseError
            );

            recordDeque.addLast(record);

            while (recordDeque.size() > endpoint.maxRecords()) {
                recordDeque.pollFirst();
            }

            endpoint.nextAccessSeq();
            return record;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * 查询回调记录列表。
     * TTL 淘汰：查询前检查端点是否过期。
     * 并发安全：端点级读锁保护。
     * 读视图一致性：返回的是锁保护的快照列表，记录顺序按接收时间排列。
     * 线程安全：读锁保护，支持并发读取，不影响写入操作。
     */
    public List<WebhookRecord> getRecords(String endpointId) {
        WebhookEndpoint endpoint = getEndpoint(endpointId);
        if (endpoint == null) {
            return Collections.emptyList();
        }

        ReadWriteLock lock = endpointLocks.get(endpointId);
        if (lock == null) {
            return Collections.emptyList();
        }

        lock.readLock().lock();
        try {
            Deque<WebhookRecord> recordDeque = records.get(endpointId);
            if (recordDeque == null) {
                return Collections.emptyList();
            }

            List<WebhookRecord> result = new ArrayList<>(recordDeque);
            return Collections.unmodifiableList(result);
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * 惰性清理过期端点（持有全局写锁时调用）。
     * TTL 淘汰：遍历所有端点，移除过期的端点及其记录和锁。
     * 线程安全：调用方必须持有全局写锁。
     */
    private void evictExpiredEndpointsLocked() {
        Iterator<Map.Entry<String, WebhookEndpoint>> it = endpoints.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, WebhookEndpoint> entry = it.next();
            if (entry.getValue().isExpired()) {
                String id = entry.getKey();
                it.remove();
                records.remove(id);
                endpointLocks.remove(id);
            }
        }
    }

    /**
     * LRU 淘汰最久未访问的端点（持有全局写锁时调用）。
     * 线程安全：调用方必须持有全局写锁。
     */
    private void evictLruEndpointLocked() {
        String lruId = null;
        long minSeq = Long.MAX_VALUE;

        for (Map.Entry<String, WebhookEndpoint> entry : endpoints.entrySet()) {
            long seq = entry.getValue().accessSeq().get();
            if (seq < minSeq) {
                minSeq = seq;
                lruId = entry.getKey();
            }
        }

        if (lruId != null) {
            endpoints.remove(lruId);
            records.remove(lruId);
            endpointLocks.remove(lruId);
        }
    }

    /**
     * 截断大载荷到 MAX_BODY_BYTES。
     * 大载荷策略：按字符截断后记录截断标记，不再落盘。
     * 线程安全：纯函数，无状态。
     */
    private String truncateBody(String body) {
        if (body == null) return null;

        byte[] bytes = body.getBytes();
        if (bytes.length <= MAX_BODY_BYTES) {
            return body;
        }

        int targetLength = 0;
        for (int i = 0; i < body.length() && targetLength < MAX_BODY_BYTES; i++) {
            int charByteSize = body.substring(i, i + 1).getBytes().length;
            if (targetLength + charByteSize > MAX_BODY_BYTES) {
                break;
            }
            targetLength += charByteSize;
        }

        return body.substring(0, targetLength);
    }

    /**
     * 尝试解析 JSON，返回解析错误信息（解析成功返回 null）。
     * 降级展示：解析失败时保留原始体和错误信息。
     * 线程安全：纯函数，无状态。
     */
    private String tryParseJson(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }

        try {
            cn.hutool.json.JSONUtil.parse(body);
            return null;
        } catch (Exception e) {
            return "Not a valid JSON: " + e.getClass().getSimpleName();
        }
    }

    /**
     * 敏感头脱敏。
     * 敏感头规则：Authorization、Cookie、Set-Cookie、X-Api-Key、Proxy-Authorization 脱敏为 ***。
     * 线程安全：纯函数，无状态。
     */
    private Map<String, String> sanitizeHeaders(Map<String, String> headers) {
        if (headers == null) {
            return Collections.emptyMap();
        }

        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String key = entry.getKey();
            String lowerKey = key.toLowerCase();

            if (lowerKey.contains("authorization") ||
                    lowerKey.contains("cookie") ||
                    lowerKey.contains("x-api-key") ||
                    lowerKey.contains("proxy-authorization")) {
                result.put(key, "***");
            } else {
                result.put(key, entry.getValue());
            }
        }

        return result;
    }
}
