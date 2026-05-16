package com.devtools.shortlink.store;

import com.devtools.shortlink.ShortLinkEntry;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

public class InMemoryShortLinkStore implements ShortLinkStore {

    private final Map<String, ShortLinkEntry> entries = new ConcurrentHashMap<>();
    private final Map<String, String> idemKeyToSlug = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> quotaPerDay = new ConcurrentHashMap<>();
    private final ReentrantLock cleanupLock = new ReentrantLock();
    private volatile boolean simulateFailure = false;

    public InMemoryShortLinkStore() {
    }

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    /**
     * 内存实现的原子创建。
     *
     * <p>Compare-and-Set 等价语义：使用 ConcurrentHashMap.putIfAbsent 实现 CAS。
     *
     * <p>时钟单调性假设：若 now < 创建时间，条目视为未过期（保守策略）。
     *
     * <p>条件写入失败补偿：调用方生成新 slug 重试。
     */
    @Override
    public WriteResult tryCreate(ShortLinkEntry entry) {
        if (simulateFailure) {
            return new WriteResult(WriteResultState.STORE_FAILURE, null);
        }

        ShortLinkEntry previous = entries.putIfAbsent(entry.slug(), entry);
        if (previous != null) {
            return new WriteResult(WriteResultState.ALREADY_EXISTS, previous);
        }
        return new WriteResult(WriteResultState.CREATED, null);
    }

    @Override
    public Optional<ShortLinkEntry> findBySlug(String slug) {
        ShortLinkEntry entry = entries.get(slug);
        if (entry == null) {
            return Optional.empty();
        }
        return Optional.of(entry);
    }

    @Override
    public Optional<ShortLinkEntry> findByIdemKey(String idemKey) {
        String slug = idemKeyToSlug.get(idemKey);
        if (slug == null) {
            return Optional.empty();
        }
        return findBySlug(slug);
    }

    @Override
    public void storeIdemKeyMapping(String idemKey, String slug) {
        idemKeyToSlug.putIfAbsent(idemKey, slug);
    }

    /**
     * 消耗一次性令牌。
     *
     * <p>Compare-and-Set 等价语义：先 get 再 put 的非原子操作，
     * 内存实现适合单测；生产环境需使用 CAS 原语。
     */
    @Override
    public boolean consumeOneTimeToken(String slug, Instant now) {
        cleanupLock.lock();
        try {
            ShortLinkEntry entry = entries.get(slug);
            if (entry == null) {
                return false;
            }
            if (!entry.oneTimeToken()) {
                return true;
            }
            if (entry.consumed()) {
                return false;
            }
            entries.put(slug, entry.withConsumed(true));
            return true;
        } finally {
            cleanupLock.unlock();
        }
    }

    @Override
    public boolean checkAndIncrementQuota(String tenantId, int dailyQuota, Instant now) {
        String key = quotaKey(tenantId, now);
        AtomicInteger counter = quotaPerDay.computeIfAbsent(key, k -> new AtomicInteger(0));

        while (true) {
            int current = counter.get();
            if (current >= dailyQuota) {
                return false;
            }
            if (counter.compareAndSet(current, current + 1)) {
                return true;
            }
        }
    }

    @Override
    public int getQuotaUsage(String tenantId) {
        AtomicInteger counter = quotaPerDay.get(quotaKey(tenantId, Instant.now()));
        return counter != null ? counter.get() : 0;
    }

    private String quotaKey(String tenantId, Instant now) {
        LocalDate date = now.atZone(ZoneId.of("UTC")).toLocalDate();
        return tenantId + ":" + date.toString();
    }

    @Override
    public void cleanup(Instant now) {
        if (!cleanupLock.tryLock()) {
            return;
        }
        try {
            entries.entrySet().removeIf(entry -> {
                ShortLinkEntry e = entry.getValue();
                if (e.expireAt() != null && now.isAfter(e.expireAt())) {
                    idemKeyToSlug.values().removeIf(slug -> slug.equals(entry.getKey()));
                    return true;
                }
                return false;
            });
        } finally {
            cleanupLock.unlock();
        }
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
        idemKeyToSlug.clear();
        quotaPerDay.clear();
    }
}
