package com.devtools.oauth2cc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * OAuth2 客户端凭证流核心服务。
 * 线程安全：使用 ConcurrentHashMap 和 per-key 互斥锁，线程安全。
 * 只读 issuer 配置快照：通过 IssuerConfigSnapshot 访问，不复制第二套。
 */
public class OAuth2CcService {

    private final TokenEndpointClient tokenEndpointClient;
    private final Clock clock;
    private final ConcurrentMap<String, CacheHolder> cache;
    private final int maxEntries;

    /**
     * per-key 缓存持有者，包含令牌条目和并发同步器。
     */
    private static class CacheHolder {
        final Object lock = new Object();
        volatile TokenCacheEntry entry;
        volatile CountDownLatch inFlightLatch;
        volatile OAuth2CcException lastFetchError;
        final AtomicInteger waitingCount = new AtomicInteger(0);

        CacheHolder(TokenCacheEntry entry) {
            this.entry = entry;
        }
    }

    /**
     * 创建默认服务实例。
     * 并发去重互斥范围：per-cache-key 级别，不同 key 并行。
     * 时钟 skew 假设：默认 CLOCK_SKEW_SECONDS=30。
     * 最坏情况单次刷新链路上界：HTTP 请求超时 + 处理，约 30 秒。
     */
    public OAuth2CcService() {
        this(new JdkTokenEndpointClient(), Clock.systemUTC(), IssuerConfigSnapshot.MAX_ISSUER_SCOPE_COMBINATIONS);
    }

    /**
     * 创建可注入依赖的服务实例（用于测试）。
     * 并发去重互斥范围：per-cache-key 级别，不同 key 并行。
     * 时钟 skew 假设：由调用者配置，默认 CLOCK_SKEW_SECONDS=30。
     * 最坏情况单次刷新链路上界：HTTP 请求超时 + 处理时间。
     */
    public OAuth2CcService(TokenEndpointClient tokenEndpointClient, Clock clock, int maxEntries) {
        this.tokenEndpointClient = tokenEndpointClient;
        this.clock = clock;
        this.cache = new ConcurrentHashMap<>(maxEntries);
        this.maxEntries = maxEntries;
    }

    /**
     * 获取令牌，支持缓存、并发合并与主动刷新。
     * 并发去重互斥范围：相同 cacheKey 内串行执行出站请求，不同 key 并行。
     * 时钟 skew 假设：在过期判断和刷新窗口中扣除 CLOCK_SKEW_SECONDS。
     * 最坏情况单次刷新链路上界：单次 HTTP 请求超时（默认 30s）+ 处理时间。
     *
     * @param request 令牌请求
     * @return 令牌结果，包含可观测字段用于对账
     */
    public TokenResult getToken(TokenRequest request) {
        validateRequest(request);

        String cacheKey = computeCacheKey(request);
        Instant now = clock.instant();
        int clockSkew = IssuerConfigSnapshot.CLOCK_SKEW_SECONDS;

        CacheHolder holder = cache.computeIfAbsent(cacheKey,
                k -> new CacheHolder(new TokenCacheEntry(request.credVersion())));

        if (holder.entry.getCredVersion() != request.credVersion()) {
            holder = cache.compute(cacheKey, (k, existing) -> {
                if (existing == null || existing.entry.getCredVersion() != request.credVersion()) {
                    return new CacheHolder(new TokenCacheEntry(request.credVersion()));
                }
                return existing;
            });
        }

        synchronized (holder.lock) {
            TokenCacheEntry entry = holder.entry;

            if (!request.forceRefresh()
                    && entry.getState() == TokenLifecycleState.CACHED
                    && !entry.isExpired(now, clockSkew)
                    && !entry.needsRefresh(now, request.refreshWindowSeconds(), clockSkew)) {
                return TokenResult.success(
                        entry.getAccessToken(),
                        entry.getTokenType(),
                        entry.getExpiresIn(),
                        entry.getIssuedAt(),
                        entry.getScope(),
                        cacheKey,
                        true,
                        false,
                        0
                );
            }

            if (holder.inFlightLatch != null) {
                holder.waitingCount.incrementAndGet();
                CountDownLatch latch = holder.inFlightLatch;
                holder.lock.notifyAll();

                try {
                    latch.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new OAuth2CcException("FETCH_INTERRUPTED", "Token fetch interrupted");
                }

                if (holder.lastFetchError != null) {
                    throw holder.lastFetchError;
                }

                int merged = holder.waitingCount.getAndSet(0);
                entry.incrementMergeCount();

                return TokenResult.success(
                        entry.getAccessToken(),
                        entry.getTokenType(),
                        entry.getExpiresIn(),
                        entry.getIssuedAt(),
                        entry.getScope(),
                        cacheKey,
                        true,
                        false,
                        merged
                );
            }

            CountDownLatch latch = new CountDownLatch(1);
            holder.inFlightLatch = latch;
            holder.lastFetchError = null;
            holder.waitingCount.set(0);

            boolean isRefresh = entry.getState() == TokenLifecycleState.CACHED;
            if (isRefresh) {
                entry.markRefreshing();
            } else {
                entry.markFetching();
            }

            try {
                TokenEndpointClient.TokenEndpointResponse response = tokenEndpointClient.fetchToken(
                        request.issuer(),
                        request.clientId(),
                        request.clientSecret(),
                        request.scope()
                );

                Instant issuedAt = clock.instant();
                entry.updateSuccess(
                        response.accessToken(),
                        response.tokenType(),
                        response.expiresIn(),
                        issuedAt,
                        response.scope()
                );

                return TokenResult.success(
                        response.accessToken(),
                        response.tokenType(),
                        response.expiresIn(),
                        issuedAt,
                        response.scope(),
                        cacheKey,
                        false,
                        isRefresh,
                        0
                );
            } catch (OAuth2CcException e) {
                holder.lastFetchError = e;
                if (isRefresh) {
                    if (entry.getState() == TokenLifecycleState.CACHED
                            && !entry.isExpired(now, clockSkew)) {
                        return TokenResult.success(
                                entry.getAccessToken(),
                                entry.getTokenType(),
                                entry.getExpiresIn(),
                                entry.getIssuedAt(),
                                entry.getScope(),
                                cacheKey,
                                true,
                                false,
                                0
                        );
                    }
                }
                entry.updateError(e.getErrorCode(), e.getErrorMessage());
                throw e;
            } finally {
                holder.inFlightLatch = null;
                latch.countDown();
            }
        }
    }

    /**
     * 验证请求参数。
     * 并发去重互斥范围：无，仅校验。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    private void validateRequest(TokenRequest request) {
        if (request == null) {
            throw new OAuth2CcException("NULL_INPUT", "Token request cannot be null");
        }

        if (request.issuer() == null || request.issuer().isBlank()) {
            throw new OAuth2CcException("ISSUER_REQUIRED", "Issuer is required");
        }

        if (request.issuer().length() > IssuerConfigSnapshot.MAX_ISSUER_LENGTH) {
            throw new OAuth2CcException("ISSUER_TOO_LONG",
                    "Issuer exceeds maximum length of " + IssuerConfigSnapshot.MAX_ISSUER_LENGTH);
        }

        if (!IssuerConfigSnapshot.isIssuerAllowed(request.issuer())) {
            throw new OAuth2CcException("ISSUER_NOT_ALLOWED",
                    "Issuer is not in whitelist", 403);
        }

        if (request.clientId() == null || request.clientId().isBlank()) {
            throw new OAuth2CcException("CLIENT_ID_REQUIRED", "Client ID is required");
        }

        if (request.clientId().length() > IssuerConfigSnapshot.MAX_CLIENT_ID_LENGTH) {
            throw new OAuth2CcException("CLIENT_ID_TOO_LONG",
                    "Client ID exceeds maximum length of " + IssuerConfigSnapshot.MAX_CLIENT_ID_LENGTH);
        }

        if (request.clientSecret() == null || request.clientSecret().isBlank()) {
            throw new OAuth2CcException("CLIENT_SECRET_REQUIRED", "Client secret is required");
        }

        if (request.clientSecret().length() > IssuerConfigSnapshot.MAX_CLIENT_SECRET_LENGTH) {
            throw new OAuth2CcException("CLIENT_SECRET_TOO_LONG",
                    "Client secret exceeds maximum length of " + IssuerConfigSnapshot.MAX_CLIENT_SECRET_LENGTH);
        }

        if (request.scope() != null && !request.scope().isBlank()) {
            if (request.scope().length() > IssuerConfigSnapshot.MAX_SCOPE_LENGTH) {
                throw new OAuth2CcException("SCOPE_TOO_LONG",
                        "Scope exceeds maximum length of " + IssuerConfigSnapshot.MAX_SCOPE_LENGTH);
            }

            if (!IssuerConfigSnapshot.isValidScope(request.scope())) {
                throw new OAuth2CcException("SCOPE_INVALID",
                        "Scope contains invalid characters; allowed: " + IssuerConfigSnapshot.SCOPE_CHARSET_PATTERN);
            }

            String[] scopes = request.scope().split(" ");
            int nonEmptyCount = 0;
            for (String s : scopes) {
                if (!s.trim().isEmpty()) {
                    nonEmptyCount++;
                }
            }
            if (nonEmptyCount > IssuerConfigSnapshot.MAX_SCOPE_COUNT) {
                throw new OAuth2CcException("SCOPE_COUNT_EXCEEDED",
                        "Number of scopes exceeds maximum of " + IssuerConfigSnapshot.MAX_SCOPE_COUNT);
            }
        }

        if (cache.size() >= maxEntries) {
            throw new OAuth2CcException("CACHE_CAPACITY_EXCEEDED",
                    "Token cache capacity exceeded; max entries: " + maxEntries);
        }
    }

    /**
     * 计算缓存键。
     * 并发去重互斥范围：无，仅哈希计算。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：O(n) 字符串拼接 + SHA-256。
     * 缓存键材料拼接仅在此处进行，不允许在适配层复制。
     */
    private String computeCacheKey(TokenRequest request) {
        String normalizedScope = IssuerConfigSnapshot.normalizeScope(request.scope());
        String material = request.issuer() + "|" + request.clientId() + "|"
                + request.credVersion() + "|" + normalizedScope;

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(material.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            return Integer.toHexString(material.hashCode());
        }
    }

    /**
     * 清除所有缓存。
     * 并发去重互斥范围：整个缓存 map。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public void clearCache() {
        cache.clear();
    }

    /**
     * 获取缓存条目数。
     * 并发去重互斥范围：无。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public int getCacheSize() {
        return cache.size();
    }

    /**
     * 获取缓存条目状态（用于测试和可观测性）。
     * 并发去重互斥范围：无。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public Map<String, TokenLifecycleState> getCacheStates() {
        java.util.Map<String, TokenLifecycleState> states = new java.util.HashMap<>();
        for (Map.Entry<String, CacheHolder> e : cache.entrySet()) {
            CacheHolder h = e.getValue();
            if (h != null && h.entry != null) {
                states.put(e.getKey(), h.entry.getState());
            }
        }
        return states;
    }
}
