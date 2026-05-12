package com.devtools.idemkey.store;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

public class InMemoryIdemKeyStore implements IdemKeyStore {

    private final Map<String, StoreEntry> entries = new ConcurrentHashMap<>();
    private final AtomicInteger currentCount = new AtomicInteger(0);
    private final ReentrantLock cleanupLock = new ReentrantLock();
    private volatile boolean simulateFailure = false;

    public InMemoryIdemKeyStore() {
    }

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    /**
     * 原子性地尝试获取或设置幂等键条目（内存实现）。
     * Compare-and-Set 等价语义：使用 ConcurrentHashMap 的 putIfAbsent 实现 CAS 语义。
     * 时钟回拨假设：若 now 早于 firstSeenAt，视为未过期（防止回拨导致错误覆盖）。
     * 最坏情况存储写入次数：1 次（首次成功）或 0 次（重复/过期但未覆盖）。
     * 线程安全：使用 ConcurrentHashMap 和 AtomicInteger 保证线程安全。
     * 多实例脑裂风险：内存存储仅限单实例，多实例部署时不适用；
     * 若误用多实例各维护一份存储，会出现脑裂（同一键在不同实例均被判定为首次）。
     */
    @Override
    public StoreResult tryAcquire(String idemKey, Instant now, long windowSeconds, int maxEntries) {
        if (simulateFailure) {
            return new StoreResult(false, null, StoreState.STORE_FAILURE);
        }

        StoreEntry existing = entries.get(idemKey);

        if (existing != null) {
            Instant expireAt = existing.firstSeenAt().plusSeconds(windowSeconds);
            boolean isExpired = now.isAfter(expireAt);

            if (!isExpired) {
                return new StoreResult(false, existing.firstSeenAt(), StoreState.DUPLICATE);
            }

            cleanupLock.lock();
            try {
                StoreEntry current = entries.get(idemKey);
                if (current != null) {
                    Instant currentExpireAt = current.firstSeenAt().plusSeconds(windowSeconds);
                    if (!now.isAfter(currentExpireAt)) {
                        return new StoreResult(false, current.firstSeenAt(), StoreState.DUPLICATE);
                    }
                    entries.remove(idemKey);
                    currentCount.decrementAndGet();
                }
            } finally {
                cleanupLock.unlock();
            }
        }

        if (currentCount.get() >= maxEntries) {
            cleanup(now);
            if (currentCount.get() >= maxEntries) {
                return new StoreResult(false, null, StoreState.WINDOW_FULL);
            }
        }

        StoreEntry newEntry = new StoreEntry(idemKey, now);
        StoreEntry previous = entries.putIfAbsent(idemKey, newEntry);

        if (previous != null) {
            return new StoreResult(false, previous.firstSeenAt(), StoreState.DUPLICATE);
        }

        currentCount.incrementAndGet();
        return new StoreResult(true, now, StoreState.ACQUIRED);
    }

    /**
     * 从内存存储中查询幂等键的现有状态。
     * Compare-and-Set 等价语义：仅读取 ConcurrentHashMap，无修改。
     * 时钟回拨假设：使用传入的 now 与存储时间比较，回拨时不视为过期。
     * 最坏情况存储写入次数：0 次。
     * 线程安全：ConcurrentHashMap 的 get 是线程安全的。
     * 多实例脑裂风险：内存存储无多实例问题；若误用多实例则各实例状态独立。
     */
    @Override
    public Optional<StoreEntry> query(String idemKey, Instant now) {
        StoreEntry entry = entries.get(idemKey);
        if (entry == null) {
            return Optional.empty();
        }
        return Optional.of(entry);
    }

    /**
     * 清除内存中的过期条目。
     * Compare-and-Set 等价语义：遍历并删除过期条目，无 CAS 语义。
     * 时钟回拨假设：使用传入的 now 判断过期，回拨时清除范围缩小。
     * 最坏情况存储写入次数：N 次（N 为过期条目数）。
     * 线程安全：使用 ReentrantLock 保证清理操作的原子性。
     * 多实例脑裂风险：无，过期清除是幂等操作。
     */
    @Override
    public void cleanup(Instant now) {
        if (!cleanupLock.tryLock()) {
            return;
        }
        try {
            entries.entrySet().removeIf(entry -> {
                Instant expireAt = entry.getValue().firstSeenAt().plusSeconds(60);
                boolean expired = now.isAfter(expireAt);
                if (expired) {
                    currentCount.decrementAndGet();
                }
                return expired;
            });
        } finally {
            cleanupLock.unlock();
        }
    }

    public int size() {
        return currentCount.get();
    }
}
