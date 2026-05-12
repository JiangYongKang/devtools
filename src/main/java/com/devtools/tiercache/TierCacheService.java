package com.devtools.tiercache;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class TierCacheService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_NAMESPACE = "INVALID_NAMESPACE";
    private static final String ERROR_CODE_NAMESPACE_NOT_FOUND = "NAMESPACE_NOT_FOUND";
    private static final String ERROR_CODE_INVALID_LEVELS = "INVALID_LEVELS";
    private static final String ERROR_CODE_INVALID_CAPACITY = "INVALID_CAPACITY";
    private static final String ERROR_CODE_INVALID_TTL = "INVALID_TTL";
    private static final String ERROR_CODE_KEY_TOO_LONG = "KEY_TOO_LONG";
    private static final String ERROR_CODE_VALUE_TOO_LARGE = "VALUE_TOO_LARGE";
    private static final String ERROR_CODE_ENTRY_TOO_LARGE = "ENTRY_TOO_LARGE";

    public static final int MAX_KEY_LENGTH = 256;
    public static final int MAX_VALUE_LENGTH = 65536;
    public static final int MAX_LEVELS = 5;
    public static final int MAX_TOTAL_CAPACITY_COUNT = 100000;
    public static final long MAX_TOTAL_CAPACITY_BYTES = 100L * 1024L * 1024L;

    private final Map<String, NamespaceCache> namespaces = new ConcurrentHashMap<>();

    private final ClockSource clockSource;

    public TierCacheService() {
        this.clockSource = System::currentTimeMillis;
    }

    public TierCacheService(ClockSource clockSource) {
        this.clockSource = clockSource;
    }

    /**
     * 创建或更新命名空间的缓存配置。
     * 层级语义：层级 0 为最热层（L1），层级数字越大访问越慢（L2, L3 等）。
     * 逐层 TTL 覆盖规则：写入时默认写入最热层（层级 0），使用该层的 TTL；
     *   读取命中后，条目晋升到更热层（层级 -1），使用目标层的 TTL。
     * 容量计数口径：由 CapacityPolicy 决定，COUNT 按条目数，ESTIMATED_BYTES 按估算字节数。
     * 近似 LRU：使用 LinkedHashMap 的访问顺序模式实现近似 LRU，访问时将条目移到最近使用端。
     * 最坏情况操作阶数：get/put 操作最坏情况 O(N)，其中 N 为层级数；
     *   单次层级内查找和淘汰为 O(1) 均摊。
     * 线程安全：每个命名空间使用独立的 ReentrantLock，操作时锁定整个命名空间，
     *   支持并发读写但同一命名空间的操作串行化。
     */
    public void createNamespace(TierCacheConfig config) {
        validateConfig(config);

        NamespaceCache cache = new NamespaceCache(
                config.namespace(),
                config.capacityPolicy(),
                config.levels(),
                clockSource
        );
        namespaces.put(config.namespace(), cache);
    }

    /**
     * 验证配置参数合法性。
     * 层级深度上界：最多 5 层。
     * 容量计数上界：COUNT 模式最多 100000 条目，ESTIMATED_BYTES 模式最多 100MB。
     */
    private void validateConfig(TierCacheConfig config) {
        if (config == null) {
            throw new TierCacheException(ERROR_CODE_NULL_INPUT, "Config cannot be null");
        }
        if (config.namespace() == null || config.namespace().isBlank()) {
            throw new TierCacheException(ERROR_CODE_INVALID_NAMESPACE, "Namespace cannot be null or empty");
        }
        if (config.levels() == null || config.levels().isEmpty()) {
            throw new TierCacheException(ERROR_CODE_INVALID_LEVELS, "Levels cannot be null or empty");
        }
        if (config.levels().size() > MAX_LEVELS) {
            throw new TierCacheException(ERROR_CODE_INVALID_LEVELS,
                    "Maximum number of levels is " + MAX_LEVELS);
        }

        long totalCapacity = 0;
        for (TierLevelConfig levelConfig : config.levels()) {
            if (levelConfig == null) {
                throw new TierCacheException(ERROR_CODE_INVALID_LEVELS, "Level config cannot be null");
            }
            if (levelConfig.ttlMillis() < 0) {
                throw new TierCacheException(ERROR_CODE_INVALID_TTL, "TTL cannot be negative");
            }
            if (levelConfig.capacity() <= 0) {
                throw new TierCacheException(ERROR_CODE_INVALID_CAPACITY, "Capacity must be positive");
            }
            totalCapacity += levelConfig.capacity();
        }

        if (config.capacityPolicy() == CapacityPolicy.COUNT
                && totalCapacity > MAX_TOTAL_CAPACITY_COUNT) {
            throw new TierCacheException(ERROR_CODE_INVALID_CAPACITY,
                    "Total capacity exceeds maximum for COUNT policy: " + MAX_TOTAL_CAPACITY_COUNT);
        }
        if (config.capacityPolicy() == CapacityPolicy.ESTIMATED_BYTES
                && totalCapacity > MAX_TOTAL_CAPACITY_BYTES) {
            throw new TierCacheException(ERROR_CODE_INVALID_CAPACITY,
                    "Total capacity exceeds maximum for ESTIMATED_BYTES policy: " + MAX_TOTAL_CAPACITY_BYTES);
        }
    }

    /**
     * 获取命名空间是否存在。
     */
    public boolean namespaceExists(String namespace) {
        return namespace != null && namespaces.containsKey(namespace);
    }

    /**
     * 写入键值对。
     * 层级回写策略：写入时默认写入最热层（层级 0）。
     * 层级传播策略：层级 0 满时，按 LRU 顺序淘汰条目并写入下一层级（层级 1）；
     *   若层级 1 也满，则继续传播到层级 2，依此类推，直到最后一层，最后一层的淘汰条目直接丢弃。
     * 逐层 TTL 覆盖规则：条目传播到下一层级时，刷新 TTL 为目标层级的 TTL。
     * 近似 LRU：在层级内使用 LinkedHashMap 的访问顺序实现。
     * 最坏情况操作阶数：O(N) 层级数 + O(1) 均摊的层级内操作。
     * 线程安全：获取命名空间锁后执行。
     */
    public TierCachePutResult put(TierCachePutRequest request) {
        if (request == null) {
            throw new TierCacheException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.namespace() == null || request.namespace().isBlank()) {
            throw new TierCacheException(ERROR_CODE_INVALID_NAMESPACE, "Namespace cannot be null or empty");
        }
        if (request.key() == null || request.key().isBlank()) {
            throw new TierCacheException(ERROR_CODE_NULL_INPUT, "Key cannot be null or empty");
        }
        if (request.key().length() > MAX_KEY_LENGTH) {
            throw new TierCacheException(ERROR_CODE_KEY_TOO_LONG,
                    "Key exceeds maximum length of " + MAX_KEY_LENGTH);
        }
        if (request.value() == null) {
            throw new TierCacheException(ERROR_CODE_NULL_INPUT, "Value cannot be null");
        }
        if (request.value().length() > MAX_VALUE_LENGTH) {
            throw new TierCacheException(ERROR_CODE_VALUE_TOO_LARGE,
                    "Value exceeds maximum length of " + MAX_VALUE_LENGTH);
        }

        NamespaceCache cache = namespaces.get(request.namespace());
        if (cache == null) {
            throw new TierCacheException(ERROR_CODE_NAMESPACE_NOT_FOUND,
                    "Namespace not found: " + request.namespace());
        }

        long estimatedSize = estimateSize(request.key(), request.value());

        cache.lock();
        try {
            if (cache.getPolicy() == CapacityPolicy.ESTIMATED_BYTES) {
                long level0Capacity = cache.getLevelCapacity(0);
                if (estimatedSize > level0Capacity) {
                    throw new TierCacheException(ERROR_CODE_ENTRY_TOO_LARGE,
                            "Entry size exceeds level 0 capacity");
                }
            }
            return cache.put(request.key(), request.value(), estimatedSize);
        } finally {
            cache.unlock();
        }
    }

    /**
     * 读取键值对。
     * 层级晋升策略：从最热层开始查询（层级 0），若在下层命中，则将条目晋升到上一层（更热层），
     *   并更新 TTL 为目标层的 TTL。
     * 回写策略：晋升时从原层级移除，写入上一层级。
     * 近似 LRU：访问任何层级都会触发该条目在其层级内的 LRU 更新（移到最近使用端）。
     * 最坏情况操作阶数：O(N) 层级遍历 + O(1) 均摊的层级内操作。
     * 线程安全：获取命名空间锁后执行。
     */
    public TierCacheGetResult get(TierCacheGetRequest request) {
        if (request == null) {
            throw new TierCacheException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.namespace() == null || request.namespace().isBlank()) {
            throw new TierCacheException(ERROR_CODE_INVALID_NAMESPACE, "Namespace cannot be null or empty");
        }
        if (request.key() == null || request.key().isBlank()) {
            throw new TierCacheException(ERROR_CODE_NULL_INPUT, "Key cannot be null or empty");
        }
        if (request.key().length() > MAX_KEY_LENGTH) {
            throw new TierCacheException(ERROR_CODE_KEY_TOO_LONG,
                    "Key exceeds maximum length of " + MAX_KEY_LENGTH);
        }

        NamespaceCache cache = namespaces.get(request.namespace());
        if (cache == null) {
            throw new TierCacheException(ERROR_CODE_NAMESPACE_NOT_FOUND,
                    "Namespace not found: " + request.namespace());
        }

        cache.lock();
        try {
            return cache.get(request.key());
        } finally {
            cache.unlock();
        }
    }

    /**
     * 获取命名空间统计信息。
     * 统计指标含义：
     *   - hitCount：总命中次数（包含晋升后的命中）
     *   - missCount：总未命中次数
     *   - evictionCount：因容量不足而淘汰的条目数
     *   - expirationCount：因 TTL 过期而移除的条目数
     */
    public TierCacheStats getStats(String namespace) {
        if (namespace == null || namespace.isBlank()) {
            throw new TierCacheException(ERROR_CODE_INVALID_NAMESPACE, "Namespace cannot be null or empty");
        }

        NamespaceCache cache = namespaces.get(namespace);
        if (cache == null) {
            throw new TierCacheException(ERROR_CODE_NAMESPACE_NOT_FOUND,
                    "Namespace not found: " + namespace);
        }

        cache.lock();
        try {
            return cache.getStats();
        } finally {
            cache.unlock();
        }
    }

    /**
     * 估算键值对的字节大小。
     * 估算口径：按 UTF-16 字符数 * 2 估算（String 的内部表示）。
     */
    private long estimateSize(String key, String value) {
        return (long) (key.length() + value.length()) * 2L;
    }

    @FunctionalInterface
    public interface ClockSource {
        long currentTimeMillis();
    }

    private static class NamespaceCache {
        private final String namespace;
        private final CapacityPolicy policy;
        private final List<TierLevelConfig> levelConfigs;
        private final List<TierLevel> levels;
        private final ClockSource clockSource;
        private final ReentrantLock lock = new ReentrantLock();
        private long hitCount = 0;
        private long missCount = 0;
        private long evictionCount = 0;
        private long expirationCount = 0;

        NamespaceCache(String namespace, CapacityPolicy policy,
                       List<TierLevelConfig> levelConfigs, ClockSource clockSource) {
            this.namespace = namespace;
            this.policy = policy;
            this.levelConfigs = new ArrayList<>(levelConfigs);
            this.levels = new ArrayList<>();
            this.clockSource = clockSource;
            for (int i = 0; i < levelConfigs.size(); i++) {
                levels.add(new TierLevel());
            }
        }

        void lock() {
            lock.lock();
        }

        void unlock() {
            lock.unlock();
        }

        CapacityPolicy getPolicy() {
            return policy;
        }

        long getLevelCapacity(int levelIndex) {
            return levelConfigs.get(levelIndex).capacity();
        }

        TierCachePutResult put(String key, String value, long estimatedSize) {
            long now = clockSource.currentTimeMillis();
            removeExpiredEntries();

            long entrySize = (policy == CapacityPolicy.COUNT) ? 1 : estimatedSize;
            long level0Capacity = levelConfigs.get(0).capacity();

            if (entrySize > level0Capacity) {
                throw new TierCacheException(ERROR_CODE_ENTRY_TOO_LARGE,
                        "Entry size exceeds level capacity");
            }

            for (int i = 0; i < levels.size(); i++) {
                if (levels.get(i).entries.containsKey(key)) {
                    TierLevel level = levels.get(i);
                    CacheEntry existing = level.entries.remove(key);
                    long removedSize = (policy == CapacityPolicy.COUNT) ? 1 : existing.estimatedSize;
                    level.currentUsage -= removedSize;
                }
            }

            long level0Ttl = levelConfigs.get(0).ttlMillis();
            long expireTime = (level0Ttl == 0) ? Long.MAX_VALUE : (now + level0Ttl);
            CacheEntry newEntry = new CacheEntry(value, estimatedSize, expireTime);

            long totalEvicted = insertIntoLevel(0, key, newEntry, entrySize, now);

            return new TierCachePutResult(true, totalEvicted);
        }

        private long insertIntoLevel(int levelIndex, String key, CacheEntry entry, long entrySize, long now) {
            TierLevel level = levels.get(levelIndex);
            long levelCapacity = levelConfigs.get(levelIndex).capacity();
            long evictedFromThisLevel = 0;

            while (level.currentUsage + entrySize > levelCapacity && !level.entries.isEmpty()) {
                Map.Entry<String, CacheEntry> oldest = level.entries.entrySet().iterator().next();
                String evictedKey = oldest.getKey();
                CacheEntry evictedEntry = oldest.getValue();
                long evictedSize = (policy == CapacityPolicy.COUNT) ? 1 : evictedEntry.estimatedSize;

                level.entries.remove(evictedKey);
                level.currentUsage -= evictedSize;
                evictedFromThisLevel++;
                evictionCount++;

                if (levelIndex + 1 < levels.size()) {
                    long nextLevelTtl = levelConfigs.get(levelIndex + 1).ttlMillis();
                    long nextExpireTime = (nextLevelTtl == 0) ? Long.MAX_VALUE : (now + nextLevelTtl);
                    CacheEntry propagatedEntry = new CacheEntry(
                            evictedEntry.value, evictedEntry.estimatedSize, nextExpireTime);
                    insertIntoLevel(levelIndex + 1, evictedKey, propagatedEntry, evictedSize, now);
                }
            }

            if (level.currentUsage + entrySize > levelCapacity) {
                return evictedFromThisLevel;
            }

            level.entries.put(key, entry);
            level.currentUsage += entrySize;

            return evictedFromThisLevel;
        }

        TierCacheGetResult get(String key) {
            long now = clockSource.currentTimeMillis();

            removeExpiredEntries();

            for (int i = 0; i < levels.size(); i++) {
                TierLevel level = levels.get(i);
                CacheEntry entry = level.entries.get(key);

                if (entry != null) {
                    if (entry.expireTime <= now) {
                        level.entries.remove(key);
                        long removedSize = (policy == CapacityPolicy.COUNT) ? 1 : entry.estimatedSize;
                        level.currentUsage -= removedSize;
                        expirationCount++;
                        continue;
                    }

                    hitCount++;

                    level.entries.remove(key);
                    level.currentUsage -= (policy == CapacityPolicy.COUNT) ? 1 : entry.estimatedSize;

                    if (i > 0) {
                        long entrySize = (policy == CapacityPolicy.COUNT) ? 1 : entry.estimatedSize;
                        long targetTtl = levelConfigs.get(i - 1).ttlMillis();
                        long newExpireTime = (targetTtl == 0) ? Long.MAX_VALUE : (now + targetTtl);
                        CacheEntry promotedEntry = new CacheEntry(entry.value, entry.estimatedSize, newExpireTime);
                        insertIntoLevel(i - 1, key, promotedEntry, entrySize, now);
                        return new TierCacheGetResult(true, i - 1, entry.value);
                    } else {
                        level.entries.put(key, entry);
                        level.currentUsage += (policy == CapacityPolicy.COUNT) ? 1 : entry.estimatedSize;
                        return new TierCacheGetResult(true, i, entry.value);
                    }
                }
            }

            missCount++;
            return new TierCacheGetResult(false, null, null);
        }

        private void removeExpiredEntries() {
            long now = clockSource.currentTimeMillis();

            for (TierLevel level : levels) {
                Iterator<Map.Entry<String, CacheEntry>> iter = level.entries.entrySet().iterator();
                while (iter.hasNext()) {
                    Map.Entry<String, CacheEntry> e = iter.next();
                    if (e.getValue().expireTime <= now) {
                        long removedSize = (policy == CapacityPolicy.COUNT) ? 1 : e.getValue().estimatedSize;
                        level.currentUsage -= removedSize;
                        iter.remove();
                        expirationCount++;
                    } else {
                        break;
                    }
                }
            }
        }

        TierCacheStats getStats() {
            long totalEntries = 0;
            long totalBytes = 0;
            long totalCapacity = 0;

            for (int i = 0; i < levels.size(); i++) {
                TierLevel level = levels.get(i);
                totalEntries += level.entries.size();
                if (policy == CapacityPolicy.ESTIMATED_BYTES) {
                    totalBytes += level.currentUsage;
                }
                totalCapacity += levelConfigs.get(i).capacity();
            }

            return new TierCacheStats(
                    namespace,
                    levels.size(),
                    totalCapacity,
                    policy,
                    totalEntries,
                    totalBytes,
                    hitCount,
                    missCount,
                    evictionCount,
                    expirationCount
            );
        }
    }

    private static class TierLevel {
        final LinkedHashMap<String, CacheEntry> entries;
        long currentUsage = 0;

        TierLevel() {
            this.entries = new LinkedHashMap<>(16, 0.75f, true);
        }
    }

    private static class CacheEntry {
        final String value;
        final long estimatedSize;
        final long expireTime;

        CacheEntry(String value, long estimatedSize, long expireTime) {
            this.value = value;
            this.estimatedSize = estimatedSize;
            this.expireTime = expireTime;
        }
    }
}
