package com.devtools.shortlink.store;

import com.devtools.shortlink.ShortLinkEntry;

import java.time.Instant;
import java.util.Optional;

public interface ShortLinkStore {

    enum WriteResultState {
        CREATED,
        ALREADY_EXISTS,
        VERSION_CONFLICT,
        STORE_FAILURE
    }

    record WriteResult(
            WriteResultState state,
            ShortLinkEntry existingEntry
    ) {
    }

    /**
     * 原子性地创建短链条目。
     *
     * <p>Compare-and-Set 等价语义：实现需提供条件写入能力，
     * slug 不存在时写入成功，存在时返回 ALREADY_EXISTS。
     *
     * <p>时钟单调性假设：使用调用方传入的 now 与 expireAt 比较，
     * 若时钟回拨导致 now < 创建时间，过期判断需保守处理。
     *
     * <p>条件写入失败补偿：调用方需实现重试逻辑，
     * 重新生成 slug 后再次尝试写入，次数不超过重试上界。
     */
    WriteResult tryCreate(ShortLinkEntry entry);

    /**
     * 查询短链条目。
     *
     * <p>重试上界：不适用，纯读取操作。
     * <p>时钟回拨假设：过期判断需保守处理。
     * <p>条件写入失败补偿：不适用。
     */
    Optional<ShortLinkEntry> findBySlug(String slug);

    /**
     * 查询幂等键对应的已有条目。
     */
    Optional<ShortLinkEntry> findByIdemKey(String idemKey);

    /**
     * 存储幂等键与 slug 的映射关系。
     */
    void storeIdemKeyMapping(String idemKey, String slug);

    /**
     * 消耗一次性令牌（消费后标记为已使用）。
     *
     * <p>Compare-and-Set 等价语义：需原子性检查 consumed 状态。
     */
    boolean consumeOneTimeToken(String slug, Instant now);

    /**
     * 检查租户日配额。
     */
    boolean checkAndIncrementQuota(String tenantId, int dailyQuota, Instant now);

    /**
     * 查询当前租户配额使用量。
     */
    int getQuotaUsage(String tenantId);

    /**
     * 清理过期条目。
     */
    void cleanup(Instant now);
}
