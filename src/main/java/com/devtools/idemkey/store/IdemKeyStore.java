package com.devtools.idemkey.store;

import java.time.Instant;
import java.util.Optional;

public interface IdemKeyStore {

    /**
     * 原子性地尝试获取或设置幂等键条目。
     * Compare-and-Set 等价语义：若键不存在则存储并返回 true；
     * 若已存在且在有效期内则返回 false 并附带首次时间；
     * 若已存在但已过期则可覆盖。
     * 时钟回拨假设：以存储后端记录的时间戳为准，
     * 若系统时钟回拨导致当前时间早于首次时间，视为未过期处理。
     * 最坏情况存储写入次数：1 次（首次成功）或 0 次（重复/过期）。
     * 线程安全：由实现类保证线程安全，多实例部署下需依赖分布式存储原子性。
     * 多实例脑裂风险：若使用非强一致存储，多实例可能同时判定同一键为首次。
     */
    StoreResult tryAcquire(String idemKey, Instant now, long windowSeconds, int maxEntries);

    /**
     * 从存储中查询幂等键的现有状态。
     * Compare-and-Set 等价语义：仅读取，不修改状态。
     * 时钟回拨假设：使用传入的 now 与存储时间比较，回拨时不视为过期。
     * 最坏情况存储写入次数：0 次，仅读取。
     * 线程安全：只读操作，线程安全；多实例下返回最近一次成功写入的状态。
     * 多实例脑裂风险：若存储最终一致，可能读到过期或不一致状态。
     */
    Optional<StoreEntry> query(String idemKey, Instant now);

    /**
     * 清除过期条目。
     * Compare-and-Set 等价语义：删除过期条目，无 CAS 语义。
     * 时钟回拨假设：使用传入的 now 判断过期，回拨时清除范围缩小。
     * 最坏情况存储写入次数：N 次（N 为过期条目数）。
     * 线程安全：由实现类保证线程安全。
     * 多实例脑裂风险：无，过期清除是幂等操作。
     */
    void cleanup(Instant now);

    record StoreEntry(
            String idemKey,
            Instant firstSeenAt
    ) {}

    record StoreResult(
            boolean acquired,
            Instant firstSeenAt,
            StoreState state
    ) {}

    enum StoreState {
        ACQUIRED,
        DUPLICATE,
        EXPIRED_AND_ACQUIRED,
        WINDOW_FULL,
        STORE_FAILURE
    }
}
