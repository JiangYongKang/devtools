package com.devtools.walletlimit;

/**
 * 计数载体抽象接口。
 * 本任务包内可替换抽象承载，生产环境替换为 Redis 集群实现。
 * 计数载体失效时抛 CARRIER_FAILED 异常，不静默降级。
 *
 * 并发语义：同一账户维度的计数与冻结操作须原子化，不同账户维度互不阻塞。
 * 峰值每秒万级钱包操作假设下，单账户维度并发操作上界由载体实现保证。
 */
public interface CountingCarrier {

    /**
     * 中文说明：滑动窗口计数增加。
     * 冻结幂等键：accountId + "|" + dimension + "|" + windowSeconds
     * 最坏情况并发操作次数上界：单账户单维度每秒 1000 次（峰值万级摊分到 10 个维度）
     * 并发评估原子化：同一账户维度通过 compute 串行化，不同维度并行。
     *
     * @param accountId 账户标识
     * @param dimension 限额维度（DEPOSIT/WITHDRAW/TRANSFER）
     * @param windowSeconds 滑动窗口长度（秒）
     * @param amount 本次操作金额（分）
     * @return 窗口内计数与金额快照
     */
    WindowSnapshot incrementAndGet(String accountId, String dimension, int windowSeconds, long amount);

    /**
     * 中文说明：获取当前窗口快照，不增加计数。
     * 用于预评估、查询剩余额度等只读场景。
     *
     * @param accountId 账户标识
     * @param dimension 限额维度
     * @param windowSeconds 滑动窗口长度（秒）
     * @return 窗口内计数与金额快照
     */
    WindowSnapshot getSnapshot(String accountId, String dimension, int windowSeconds);

    /**
     * 中文说明：标记账户维度冻结。
     * 冻结幂等键：accountId + "|" + dimension + "|freeze"
     * 重复冻结为幂等操作，不延长 TTL。
     *
     * @param accountId 账户标识
     * @param dimension 限额维度
     * @param freezeTtlSeconds 冻结 TTL（秒）
     * @return 冻结信息快照
     */
    FreezeSnapshot freeze(String accountId, String dimension, int freezeTtlSeconds);

    /**
     * 中文说明：检查账户维度是否冻结。
     * 已冻结账户须返回阻断 witness，禁止静默放行。
     *
     * @param accountId 账户标识
     * @param dimension 限额维度
     * @return 冻结信息快照，未冻结返回 null
     */
    FreezeSnapshot checkFreeze(String accountId, String dimension);

    /**
     * 中文说明：清理过期窗口与冻结记录。
     * 占位实现，生产环境由 Redis TTL 自动处理。
     *
     * @param accountId 账户标识
     * @param dimension 限额维度
     */
    void purgeExpired(String accountId, String dimension);

    /**
     * 中文说明：窗口计数快照。
     * 包含窗口起始时间、已用次数、已用金额。
     */
    record WindowSnapshot(
            long windowStart,
            long usedCount,
            long usedAmount,
            boolean carrierValid
    ) {
    }

    /**
     * 中文说明：冻结快照。
     * 包含冻结维度、冻结起始时间、解冻时间。
     */
    record FreezeSnapshot(
            String dimension,
            long frozenAt,
            long unfreezeAt,
            boolean frozen
    ) {
    }
}
