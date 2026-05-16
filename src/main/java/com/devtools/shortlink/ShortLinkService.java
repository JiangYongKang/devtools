package com.devtools.shortlink;

import com.devtools.shortlink.store.InMemoryShortLinkStore;
import com.devtools.shortlink.store.ShortLinkStore;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;

public class ShortLinkService {

    public static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    public static final String ERROR_CODE_INVALID_URL = "INVALID_URL";
    public static final String ERROR_CODE_URL_TOO_LONG = "URL_TOO_LONG";
    public static final String ERROR_CODE_SCHEME_NOT_ALLOWED = "SCHEME_NOT_ALLOWED";
    public static final String ERROR_CODE_PRIVATE_NETWORK = "PRIVATE_NETWORK";
    public static final String ERROR_CODE_FILE_PROTOCOL = "FILE_PROTOCOL";
    public static final String ERROR_CODE_FRAGMENT_TOO_LONG = "FRAGMENT_TOO_LONG";
    public static final String ERROR_CODE_NOT_IN_ALLOWLIST = "NOT_IN_ALLOWLIST";
    public static final String ERROR_CODE_RESERVED_WORD = "RESERVED_WORD";
    public static final String ERROR_CODE_BRAND_CONFLICT = "BRAND_CONFLICT";
    public static final String ERROR_CODE_CUSTOM_SLUG_EXISTS = "CUSTOM_SLUG_EXISTS";
    public static final String ERROR_CODE_COLLISION_EXHAUSTED = "COLLISION_EXHAUSTED";
    public static final String ERROR_CODE_QUOTA_EXHAUSTED = "QUOTA_EXHAUSTED";
    public static final String ERROR_CODE_SLUG_NOT_FOUND = "SLUG_NOT_FOUND";
    public static final String ERROR_CODE_SLUG_EXPIRED = "SLUG_EXPIRED";
    public static final String ERROR_CODE_ONE_TIME_CONSUMED = "ONE_TIME_CONSUMED";
    public static final String ERROR_CODE_INVALID_SLUG_FORMAT = "INVALID_SLUG_FORMAT";
    public static final String ERROR_CODE_STORE_FAILURE = "STORE_FAILURE";

    private final ShortLinkStore store;
    private final UrlSecurityValidator urlValidator;
    private final Clock clock;
    private final int collisionRetryUpperBound;
    private final int tenantDailyQuota;

    /**
     * 构造短链服务。
     *
     * <p>重试上界：使用配置中的 collisionRetryUpperBound，默认 8 次。
     * 超过该界限则视为碰撞耗尽，抛出 COLLISION_EXHAUSTED。
     *
     * <p>时钟单调性假设：使用传入的 Clock 实例，单测可注入替身时钟；
     * 时钟回拨时过期判断需保守处理（不提前过期）。
     *
     * <p>条件写入失败补偿：通过循环重试重新生成 slug，
     * 每次失败后记录重试次数，达到上限后报错。
     *
     * <p>租户隔离契约：通过 tenantId 参数实现逻辑隔离；
     * 单租户配额独立，与 DOC 对齐说明。
     *
     * <p>盐轮换可见性：fingerprintSalt 由调用方传入；
     * 服务不保存盐值历史，轮换由调用方控制。
     */
    public ShortLinkService() {
        this(new InMemoryShortLinkStore(), new UrlSecurityValidator(),
                Clock.systemUTC(), ShortLinkConfig.DEFAULT_COLLISION_RETRY_UPPER_BOUND,
                ShortLinkConfig.DEFAULT_TENANT_DAILY_QUOTA);
    }

    public ShortLinkService(ShortLinkStore store, UrlSecurityValidator urlValidator,
                            Clock clock, int collisionRetryUpperBound, int tenantDailyQuota) {
        this.store = store;
        this.urlValidator = urlValidator;
        this.clock = clock;
        this.collisionRetryUpperBound = collisionRetryUpperBound;
        this.tenantDailyQuota = tenantDailyQuota;
    }

    /**
     * 生成短链。
     *
     * <p>重试上界：碰撞重试次数不超过 collisionRetryUpperBound，
     * 每次重试重新生成 slug 并尝试条件写入。
     *
     * <p>时钟单调性假设：使用 clock.instant() 获取当前时间；
     * 若时钟回拨，过期时间点保持不变，不静默延长未声明 TTL。
     *
     * <p>条件写入失败补偿：
     * <ul>
     *   <li>碰撞：重新生成 slug 重试</li>
     *   <li>配额耗尽：直接报错，无补偿</li>
     *   <li>幂等命中：返回已有结果</li>
     * </ul>
     *
     * <p>保留词检查：在 slug 生成后立即检查，
     * 命中保留词或品牌冲突则视为碰撞并计入重试次数。
     */
    public ShortLinkResult create(ShortLinkRequest request) {
        if (request == null) {
            throw new ShortLinkException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.targetUrl() == null) {
            throw new ShortLinkException(ERROR_CODE_NULL_INPUT, "Target URL cannot be null");
        }

        String normalizedUrl = urlValidator.validateAndNormalize(request.targetUrl());

        String tenantId = request.tenantId() != null ? request.tenantId() : "default";

        String idemKey = request.idemKey();
        if (idemKey != null && !idemKey.isEmpty()) {
            Optional<ShortLinkEntry> existing = store.findByIdemKey(idemKey);
            if (existing.isPresent()) {
                return toResult(existing.get(), 0);
            }
        }

        if (!store.checkAndIncrementQuota(tenantId, tenantDailyQuota, clock.instant())) {
            throw new ShortLinkException(ERROR_CODE_QUOTA_EXHAUSTED,
                    "Tenant daily quota exhausted",
                    "Quota: " + tenantDailyQuota + ", Usage: " + store.getQuotaUsage(tenantId));
        }

        String slug;
        int retries = 0;
        ShortLinkStore.WriteResult writeResult = null;

        SlugGenerator generator = new SlugGenerator(
                request.getAlphabetOrDefault(),
                request.getMinSlugLengthOrDefault()
        );

        Instant now = clock.instant();
        long ttlSeconds = request.getTtlSecondsOrDefault();
        Instant expireAt = ttlSeconds == Long.MAX_VALUE
                ? Instant.ofEpochMilli(Long.MAX_VALUE)
                : now.plusSeconds(ttlSeconds);

        if (request.customSlug() != null && !request.customSlug().isEmpty()) {
            slug = request.customSlug();
            if (!generator.isValidFormat(slug)) {
                throw new ShortLinkException(ERROR_CODE_INVALID_SLUG_FORMAT,
                        "Custom slug format invalid");
            }
            if (ShortLinkConfig.isReservedWord(slug)) {
                if (ShortLinkConfig.getReservedWords().contains(slug.toLowerCase())) {
                    throw new ShortLinkException(ERROR_CODE_RESERVED_WORD,
                            "Custom slug is a reserved word");
                } else {
                    throw new ShortLinkException(ERROR_CODE_BRAND_CONFLICT,
                            "Custom slug conflicts with protected brand name");
                }
            }

            String fingerprint = computeFingerprint(normalizedUrl, request.fingerprintSalt());
            ShortLinkEntry entry = new ShortLinkEntry(
                    slug, normalizedUrl, tenantId, now, expireAt,
                    fingerprint, request.isOneTimeTokenOrDefault(), false
            );

            writeResult = store.tryCreate(entry);
            if (writeResult.state() == ShortLinkStore.WriteResultState.ALREADY_EXISTS) {
                throw new ShortLinkException(ERROR_CODE_CUSTOM_SLUG_EXISTS,
                        "Custom slug already exists");
            }
            if (writeResult.state() == ShortLinkStore.WriteResultState.STORE_FAILURE) {
                throw new ShortLinkException(ERROR_CODE_STORE_FAILURE, "Storage operation failed");
            }

            if (idemKey != null && !idemKey.isEmpty()) {
                store.storeIdemKeyMapping(idemKey, slug);
            }
            return toResult(entry, 0);
        }

        while (retries <= collisionRetryUpperBound) {
            slug = generator.generateRandom();

            if (ShortLinkConfig.isReservedWord(slug)) {
                retries++;
                continue;
            }

            String fingerprint = computeFingerprint(normalizedUrl, request.fingerprintSalt());
            ShortLinkEntry entry = new ShortLinkEntry(
                    slug, normalizedUrl, tenantId, now, expireAt,
                    fingerprint, request.isOneTimeTokenOrDefault(), false
            );

            writeResult = store.tryCreate(entry);

            if (writeResult.state() == ShortLinkStore.WriteResultState.CREATED) {
                if (idemKey != null && !idemKey.isEmpty()) {
                    store.storeIdemKeyMapping(idemKey, slug);
                }
                return toResult(entry, retries);
            }

            if (writeResult.state() == ShortLinkStore.WriteResultState.STORE_FAILURE) {
                throw new ShortLinkException(ERROR_CODE_STORE_FAILURE, "Storage operation failed");
            }

            retries++;
        }

        throw new ShortLinkException(ERROR_CODE_COLLISION_EXHAUSTED,
                "Collision retry exhausted after " + retries + " attempts",
                "Retry upper bound: " + collisionRetryUpperBound,
                retries);
    }

    /**
     * 解析短链并返回目标 URL（用于重定向决策）。
     *
     * <p>重试上界：解析操作无重试。
     *
     * <p>时钟单调性假设：使用 clock.instant() 与存储的 expireAt 比较；
     * 若时钟回拨导致 now < 创建时间，条目视为未过期（保守策略）。
     *
     * <p>条件写入失败补偿：一次性令牌消耗失败（并发场景）时，
     * 返回 ONE_TIME_CONSUMED 错误，不进行补偿重试。
     *
     * <p>安全校验同源：解析阶段不重复 URL 校验，
     * 依赖创建时的同源校验结果，禁止在适配层复制第二套校验逻辑。
     */
    public ShortLinkEntry resolve(String slug) {
        if (slug == null || slug.isEmpty()) {
            throw new ShortLinkException(ERROR_CODE_NULL_INPUT, "Slug cannot be null or empty");
        }

        Optional<ShortLinkEntry> entryOpt = store.findBySlug(slug);
        if (entryOpt.isEmpty()) {
            throw new ShortLinkException(ERROR_CODE_SLUG_NOT_FOUND, "Slug not found");
        }

        ShortLinkEntry entry = entryOpt.get();
        Instant now = clock.instant();

        if (entry.expireAt() != null && !entry.expireAt().equals(Instant.ofEpochMilli(Long.MAX_VALUE))) {
            if (now.isAfter(entry.expireAt())) {
                throw new ShortLinkException(ERROR_CODE_SLUG_EXPIRED, "Slug has expired");
            }
        }

        if (entry.oneTimeToken()) {
            if (!store.consumeOneTimeToken(slug, now)) {
                throw new ShortLinkException(ERROR_CODE_ONE_TIME_CONSUMED,
                        "One-time token already consumed");
            }
        }

        return entry;
    }

    /**
     * 查询短链元信息（不触发一次性消耗）。
     */
    public Optional<ShortLinkEntry> query(String slug) {
        if (slug == null || slug.isEmpty()) {
            return Optional.empty();
        }
        return store.findBySlug(slug);
    }

    /**
     * 计算指纹（用于点击归因对账）。
     *
     * <p>盐轮换可见性：salt 由调用方控制轮换；
     * 本服务不存储盐值历史，每次调用使用传入的 salt。
     */
    private String computeFingerprint(String url, String salt) {
        String material = salt != null ? (salt + ":" + url) : url;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(material.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new ShortLinkException("HASH_ERROR", "SHA-256 not available", e);
        }
    }

    private ShortLinkResult toResult(ShortLinkEntry entry, int retries) {
        return new ShortLinkResult(
                entry.slug(),
                entry.targetUrl(),
                entry.tenantId(),
                entry.createdAt(),
                entry.expireAt().equals(Instant.ofEpochMilli(Long.MAX_VALUE)) ? null : entry.expireAt(),
                entry.fingerprint(),
                entry.oneTimeToken(),
                retries,
                ShortLinkConfig.POLICY_VERSION,
                ShortLinkConfig.ALPHABET_VERSION
        );
    }

    public ShortLinkStore getStore() {
        return store;
    }

    public UrlSecurityValidator getUrlValidator() {
        return urlValidator;
    }

    public Clock getClock() {
        return clock;
    }

    public int getCollisionRetryUpperBound() {
        return collisionRetryUpperBound;
    }

    public int getTenantDailyQuota() {
        return tenantDailyQuota;
    }

    public static String getErrorCodeNullInput() {
        return ERROR_CODE_NULL_INPUT;
    }

    public static String getErrorCodeCollisionExhausted() {
        return ERROR_CODE_COLLISION_EXHAUSTED;
    }

    public static String getErrorCodeQuotaExhausted() {
        return ERROR_CODE_QUOTA_EXHAUSTED;
    }

    public static String getErrorCodeSlugNotFound() {
        return ERROR_CODE_SLUG_NOT_FOUND;
    }

    public static String getErrorCodePrivateNetwork() {
        return ERROR_CODE_PRIVATE_NETWORK;
    }

    public static String getErrorCodeFileProtocol() {
        return ERROR_CODE_FILE_PROTOCOL;
    }

    public static String getErrorCodeReservedWord() {
        return ERROR_CODE_RESERVED_WORD;
    }

    public static String getErrorCodeInvalidUrl() {
        return ERROR_CODE_INVALID_URL;
    }
}
