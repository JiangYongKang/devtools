package com.devtools.schedidem.lease;

import com.devtools.schedidem.SchedIdemConfig;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;

public class InMemoryLeaseStore implements LeaseStore {

    private final ConcurrentMap<String, AtomicReference<LeaseEntry>> entries = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, List<LeaseEntry>> history = new ConcurrentHashMap<>();

    public InMemoryLeaseStore() {
    }

    /**
     * 尝试获取互斥租约。
     * 时钟 skew 假设：使用传入的 now 时间，允许各实例时钟存在最大 skew（通常 < 1 秒）。
     * 互斥租约时长：由 ttlSeconds 参数控制，建议设置为业务执行时间上界 + 时钟 skew 余量。
     * 最坏情况判定次数：1 次 CAS 操作，并发下可能有自旋重试。
     * 线程安全：通过 ConcurrentHashMap + AtomicReference 保证多线程安全。
     */
    @Override
    public Optional<LeaseEntry> tryAcquire(String logicalKey, Instant now, long ttlSeconds, String instanceId) {
        AtomicReference<LeaseEntry> ref = entries.computeIfAbsent(logicalKey, k -> new AtomicReference<>());
        LeaseEntry current = ref.get();
        Instant expiresAt = now.plusSeconds(ttlSeconds);

        if (current == null || now.isAfter(current.expiresAt())) {
            LeaseEntry newEntry = new LeaseEntry(logicalKey, instanceId, now, expiresAt, null, null, null);
            if (ref.compareAndSet(current, newEntry)) {
                addToHistory(logicalKey, newEntry);
                return Optional.of(newEntry);
            }
            return Optional.empty();
        }

        return Optional.empty();
    }

    /**
     * 查询当前租约状态。
     * 时钟 skew 假设：使用传入的 now 与存储的 expiresAt 比较。
     * 互斥租约时长：与 tryAcquire 一致。
     * 最坏情况判定次数：1 次读取，无修改。
     * 线程安全：只读操作，无锁。
     */
    @Override
    public Optional<LeaseEntry> query(String logicalKey, Instant now) {
        AtomicReference<LeaseEntry> ref = entries.get(logicalKey);
        if (ref == null) {
            return Optional.empty();
        }
        LeaseEntry entry = ref.get();
        if (entry == null || now.isAfter(entry.expiresAt())) {
            return Optional.empty();
        }
        return Optional.of(entry);
    }

    /**
     * 获取当前租约（不检查过期）。
     * 时钟 skew 假设：不检查时间，仅返回存储值。
     * 互斥租约时长：无。
     * 最坏情况判定次数：1 次读取。
     * 线程安全：只读操作。
     */
    @Override
    public Optional<LeaseEntry> getCurrent(String logicalKey) {
        AtomicReference<LeaseEntry> ref = entries.get(logicalKey);
        if (ref == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(ref.get());
    }

    /**
     * 设置带目标触发时间的租约（用于幂等判定）。
     * 时钟 skew 假设：目标触发时间作为快照值，不随时间变化。
     * 互斥租约时长：由 ttlSeconds 参数控制。
     * 最坏情况判定次数：1 次 CAS。
     * 线程安全：CAS 原子操作。
     */
    public Optional<LeaseEntry> tryAcquireWithTarget(
            String logicalKey,
            Instant now,
            long ttlSeconds,
            String instanceId,
            Instant targetFireTime,
            String idemSalt,
            String expressionVersion
    ) {
        AtomicReference<LeaseEntry> ref = entries.computeIfAbsent(logicalKey, k -> new AtomicReference<>());
        LeaseEntry current = ref.get();
        Instant expiresAt = now.plusSeconds(ttlSeconds);

        LeaseEntry newEntry = new LeaseEntry(logicalKey, instanceId, now, expiresAt, targetFireTime, idemSalt, expressionVersion);

        if (current == null || now.isAfter(current.expiresAt())) {
            if (ref.compareAndSet(current, newEntry)) {
                addToHistory(logicalKey, newEntry);
                return Optional.of(newEntry);
            }
            return Optional.empty();
        }

        if (current.targetFireTime() != null && current.targetFireTime().equals(targetFireTime)
                && current.idemSalt() != null && current.idemSalt().equals(idemSalt)
                && current.expressionVersion() != null && current.expressionVersion().equals(expressionVersion)) {
            return Optional.empty();
        }

        return Optional.empty();
    }

    /**
     * 查询历史记录。
     * 时钟 skew 假设：历史记录为快照，不随时间变化。
     * 互斥租约时长：无。
     * 最坏情况判定次数：1 次读取。
     * 线程安全：返回不可变副本。
     */
    public List<LeaseEntry> getHistory(String logicalKey) {
        List<LeaseEntry> list = history.get(logicalKey);
        if (list == null) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<>(list));
    }

    private void addToHistory(String logicalKey, LeaseEntry entry) {
        history.compute(logicalKey, (k, list) -> {
            List<LeaseEntry> newList = list == null ? new ArrayList<>() : new ArrayList<>(list);
            newList.add(entry);
            while (newList.size() > SchedIdemConfig.MAX_HISTORY_RECORDS) {
                newList.remove(0);
            }
            return newList;
        });
    }
}
