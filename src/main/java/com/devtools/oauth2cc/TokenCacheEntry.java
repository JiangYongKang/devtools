package com.devtools.oauth2cc;

import java.time.Instant;

/**
 * 缓存条目，包含令牌数据和生命周期状态。
 * 线程安全：关键字段使用 volatile，状态更新通过显式同步或 CAS 操作（由调用者负责）。
 */
public class TokenCacheEntry {

    private volatile String accessToken;
    private volatile String tokenType;
    private volatile String scope;
    private volatile Instant issuedAt;
    private volatile Instant expiresAt;
    private volatile int expiresIn;
    private volatile TokenLifecycleState state;
    private volatile String errorCode;
    private volatile String errorMessage;
    private final int credVersion;
    private volatile int fetchCount;
    private volatile int mergeCount;

    /**
     * 创建缓存条目。
     * 并发去重互斥范围：无，由缓存容器保证。
     * 时钟 skew 假设：expiresAt 已考虑 clock skew。
     * 最坏情况单次刷新链路上界：无。
     */
    public TokenCacheEntry(int credVersion) {
        this.credVersion = credVersion;
        this.state = TokenLifecycleState.INIT;
        this.fetchCount = 0;
        this.mergeCount = 0;
    }

    /**
     * 标记正在获取中。
     * 并发去重互斥范围：调用者需要在缓存键维度同步。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public void markFetching() {
        this.state = TokenLifecycleState.FETCHING;
    }

    /**
     * 标记正在刷新中。
     * 并发去重互斥范围：调用者需要在缓存键维度同步。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public void markRefreshing() {
        this.state = TokenLifecycleState.REFRESHING;
    }

    /**
     * 更新为缓存有效状态。
     * 并发去重互斥范围：调用者需要在缓存键维度同步。
     * 时钟 skew 假设：issuedAt 已为当前时间。
     * 最坏情况单次刷新链路上界：无。
     */
    public void updateSuccess(
            String accessToken,
            String tokenType,
            int expiresIn,
            Instant issuedAt,
            String scope
    ) {
        this.accessToken = accessToken;
        this.tokenType = tokenType;
        this.expiresIn = expiresIn;
        this.issuedAt = issuedAt;
        this.expiresAt = issuedAt.plusSeconds(expiresIn);
        this.scope = scope;
        this.state = TokenLifecycleState.CACHED;
        this.errorCode = null;
        this.errorMessage = null;
        this.fetchCount++;
    }

    /**
     * 更新为错误状态。
     * 并发去重互斥范围：调用者需要在缓存键维度同步。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public void updateError(String errorCode, String errorMessage) {
        this.state = TokenLifecycleState.ERROR;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    /**
     * 增加合并计数。
     * 并发去重互斥范围：调用者需要在缓存键维度同步。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public void incrementMergeCount() {
        this.mergeCount++;
    }

    /**
     * 检查是否需要刷新。
     * 并发去重互斥范围：无，仅读取 volatile 字段。
     * 时钟 skew 假设：refreshWindowSeconds 已考虑，且 expiresAt 已包含 clock skew 余量。
     * 最坏情况单次刷新链路上界：无。
     */
    public boolean needsRefresh(Instant now, int refreshWindowSeconds, int clockSkewSeconds) {
        if (state != TokenLifecycleState.CACHED || expiresAt == null) {
            return true;
        }
        Instant refreshThreshold = expiresAt.minusSeconds(refreshWindowSeconds + clockSkewSeconds);
        return now.isAfter(refreshThreshold);
    }

    /**
     * 检查是否已过期。
     * 并发去重互斥范围：无，仅读取 volatile 字段。
     * 时钟 skew 假设：clockSkewSeconds 已考虑。
     * 最坏情况单次刷新链路上界：无。
     */
    public boolean isExpired(Instant now, int clockSkewSeconds) {
        if (expiresAt == null) {
            return true;
        }
        return now.isAfter(expiresAt.minusSeconds(clockSkewSeconds));
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getTokenType() {
        return tokenType;
    }

    public String getScope() {
        return scope;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public int getExpiresIn() {
        return expiresIn;
    }

    public TokenLifecycleState getState() {
        return state;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public int getCredVersion() {
        return credVersion;
    }

    public int getFetchCount() {
        return fetchCount;
    }

    public int getMergeCount() {
        return mergeCount;
    }
}
