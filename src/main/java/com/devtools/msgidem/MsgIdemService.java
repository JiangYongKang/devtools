package com.devtools.msgidem;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.regex.Pattern;

import com.devtools.msgidem.store.InMemoryMsgIdemStore;
import com.devtools.msgidem.store.MsgIdemStore;
import com.devtools.msgidem.store.MsgIdemStore.StoreEntry;

@org.springframework.stereotype.Service
public class MsgIdemService {

    public static final Pattern BUSINESS_KEY_PATTERN = Pattern.compile("^[a-zA-Z0-9_\\-]{1,256}$");
    public static final Pattern DELIVERY_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9_\\-]{1,128}$");

    private final MsgIdemStore store;
    private final Clock clock;

    public MsgIdemService() {
        this(new InMemoryMsgIdemStore(), Clock.systemUTC());
    }

    public MsgIdemService(MsgIdemStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public MsgIdemStore getStore() {
        return store;
    }

    public Clock getClock() {
        return clock;
    }

    /**
     * 校验业务幂等键格式。
     * 并发语义：纯验证操作，无状态，多线程并发安全。
     * 时钟假设：不依赖时钟。
     * 最坏情况存储读写次数：0 次。
     * 线程安全：纯函数，无共享状态，线程安全。
     */
    public boolean isValidBusinessKey(String businessKey) {
        if (businessKey == null || businessKey.isBlank()) {
            return false;
        }
        return BUSINESS_KEY_PATTERN.matcher(businessKey).matches();
    }

    /**
     * 校验投递 ID 格式。
     * 并发语义：纯验证操作，无状态，多线程并发安全。
     * 时钟假设：不依赖时钟。
     * 最坏情况存储读写次数：0 次。
     * 线程安全：纯函数，无共享状态，线程安全。
     */
    public boolean isValidDeliveryId(String deliveryId) {
        if (deliveryId == null || deliveryId.isBlank()) {
            return false;
        }
        return DELIVERY_ID_PATTERN.matcher(deliveryId).matches();
    }

    /**
     * 生成复合去重键。
     * 并发语义：纯计算操作，无状态，多线程并发安全。
     * 时钟假设：不依赖时钟。
     * 最坏情况存储读写次数：0 次。
     * 线程安全：纯函数，无共享状态，线程安全。
     */
    public String generateCompositeKey(String businessKey, String deliveryId) {
        if (!isValidBusinessKey(businessKey)) {
            throw new MsgIdemException("INVALID_BUSINESS_KEY",
                    "Invalid businessKey: must match " + BUSINESS_KEY_PATTERN.pattern());
        }
        if (!isValidDeliveryId(deliveryId)) {
            throw new MsgIdemException("INVALID_DELIVERY_ID",
                    "Invalid deliveryId: must match " + DELIVERY_ID_PATTERN.pattern());
        }

        String combined = businessKey + "|" + deliveryId;
        return hashSha256(combined);
    }

    /**
     * 入口去重检查：根据业务幂等键和投递 ID 判断是否应处理。
     * 并发语义：同一复合键并发消费互斥，通过 putIfAbsent 原子操作保证首次创建的一致性；
     * 不同键之间无互斥，可并行处理。
     * 时钟假设：使用 clock.instant() 获取当前时间，若时钟回拨导致 now < firstSeenAt，
     * 视为窗口未过期（防止错误放行已去重消息）。
     * 最坏情况存储读写次数：2 次读取 + 1 次写入（首次），或 1 次读取（重复）。
     * 线程安全：依赖 store 的线程安全实现，InMemoryMsgIdemStore 使用 ConcurrentHashMap。
     */
    public MsgIdemResult checkAndStartProcessing(MsgIdemRequest request) {
        validateRequest(request);

        String compositeKey = generateCompositeKey(request.businessKey(), request.deliveryId());
        Instant now = clock.instant();
        MsgIdemConfig config = request.config() != null ? request.config() : MsgIdemConfig.defaultConfig();

        StoreEntry entry;
        try {
            entry = store.createOrGetEntry(compositeKey, now);
        } catch (RuntimeException e) {
            throw new MsgIdemException("STORE_FAILURE", "Storage operation failed: " + e.getMessage(), e);
        }

        return evaluateState(entry, config, now, compositeKey);
    }

    /**
     * 标记处理成功。
     * 并发语义：同一键的成功与其他状态迁移互斥，DEAD_LETTER 或 SUCCESS 状态不可逆转。
     * 时钟假设：使用传入的 now 作为成功时间戳。
     * 最坏情况存储读写次数：1 次读取 + 1 次写入。
     * 线程安全：终态写入是幂等的，多次调用结果一致。
     */
    public MsgIdemResult markSuccess(String compositeKey, MsgIdemConfig config) {
        Instant now = clock.instant();
        StoreEntry entry = store.updateStatus(compositeKey, MsgIdemState.SUCCESS, now);

        if (entry == null) {
            throw new MsgIdemException("KEY_NOT_FOUND", "Entry not found for key: " + compositeKey);
        }

        int remaining = config.maxRetryBudget() - entry.retryCount();
        return new MsgIdemResult(
                compositeKey,
                entry.state(),
                entry.firstSeenAt(),
                entry.lastAttemptAt(),
                entry.retryCount(),
                Math.max(0, remaining),
                entry.deadLetterReason(),
                null
        );
    }

    /**
     * 标记处理失败并检查是否应继续重试。
     * 并发语义：同一键的失败处理与其他重试操作竞争，预算检查基于最新状态。
     * 时钟假设：使用传入的 now 更新最后尝试时间。
     * 最坏情况存储读写次数：1 次读取 + 1 次写入（重试），或 1 次读取 + 1 次写入（死信）。
     * 线程安全：预算递增是原子的，死信标记不可逆转。
     */
    public MsgIdemResult markFailure(String compositeKey, String errorMessage, MsgIdemConfig config) {
        Instant now = clock.instant();
        StoreEntry current = store.getEntry(compositeKey);

        if (current == null) {
            throw new MsgIdemException("KEY_NOT_FOUND", "Entry not found for key: " + compositeKey);
        }

        if (current.state() == MsgIdemState.SUCCESS || current.state() == MsgIdemState.DEAD_LETTER) {
            return buildResult(current, config, compositeKey);
        }

        int nextRetryCount = current.retryCount() + 1;
        int remainingBudget = config.maxRetryBudget() - nextRetryCount;

        if (remainingBudget < 0) {
            StoreEntry deadEntry = store.markDeadLetter(
                    compositeKey,
                    DeadLetterReason.RETRY_BUDGET_EXHAUSTED,
                    errorMessage,
                    now
            );
            return buildResult(deadEntry, config, compositeKey);
        }

        StoreEntry retryEntry = store.incrementRetry(compositeKey, now);
        return buildResult(retryEntry, config, compositeKey);
    }

    /**
     * 手动标记为死信（运维回放或特殊处理场景）。
     * 并发语义：强制状态迁移，忽略当前状态（除已死信外）。
     * 时钟假设：使用传入的 now 作为死信时间戳。
     * 最坏情况存储读写次数：1 次读取 + 1 次写入。
     * 线程安全：死信状态不可逆转。
     */
    public MsgIdemResult markManualDeadLetter(
            String compositeKey,
            DeadLetterReason reason,
            String errorMessage
    ) {
        Instant now = clock.instant();
        StoreEntry entry = store.markDeadLetter(compositeKey, reason, errorMessage, now);

        if (entry == null) {
            throw new MsgIdemException("KEY_NOT_FOUND", "Entry not found for key: " + compositeKey);
        }

        return new MsgIdemResult(
                compositeKey,
                entry.state(),
                entry.firstSeenAt(),
                entry.lastAttemptAt(),
                entry.retryCount(),
                0,
                entry.deadLetterReason(),
                entry.lastErrorMessage()
        );
    }

    /**
     * 查询当前状态（不影响状态迁移）。
     * 并发语义：只读操作，不修改任何状态。
     * 时钟假设：使用当前时间判断窗口是否过期。
     * 最坏情况存储读写次数：1 次读取。
     * 线程安全：纯读取，线程安全。
     */
    public MsgIdemResult queryState(String compositeKey, MsgIdemConfig config) {
        StoreEntry entry = store.query(compositeKey).orElse(null);

        if (entry == null) {
            throw new MsgIdemException("KEY_NOT_FOUND", "Entry not found for key: " + compositeKey);
        }

        Instant now = clock.instant();
        return evaluateState(entry, config, now, compositeKey);
    }

    /**
     * 组装死信载荷。
     * 并发语义：只读数据组装，不修改存储状态。
     * 时钟假设：使用当前时间作为死信时间戳。
     * 最坏情况存储读写次数：1 次读取。
     * 线程安全：纯读取与组装，线程安全。
     */
    public DeadLetterPayload assembleDeadLetterPayload(
            String businessKey,
            String deliveryId,
            DeadLetterReason reason,
            String originalMessage,
            Map<String, String> metadata
    ) {
        String compositeKey = generateCompositeKey(businessKey, deliveryId);
        StoreEntry entry = store.query(compositeKey).orElse(null);
        Instant now = clock.instant();

        if (entry == null) {
            return new DeadLetterPayload(
                    compositeKey,
                    businessKey,
                    deliveryId,
                    reason,
                    originalMessage,
                    metadata,
                    0,
                    now,
                    now,
                    "No tracking entry found"
            );
        }

        return new DeadLetterPayload(
                compositeKey,
                businessKey,
                deliveryId,
                entry.deadLetterReason() != null ? entry.deadLetterReason() : reason,
                originalMessage,
                metadata,
                entry.retryCount(),
                entry.firstSeenAt(),
                now,
                entry.lastErrorMessage()
        );
    }

    /**
     * 清理过期窗口的条目。
     * 并发语义：批量过期清理，与正常读写并发安全（依赖存储实现）。
     * 时钟假设：使用当前时间计算过期时间点。
     * 最坏情况存储读写次数：N 次读取 + M 次删除（M <= N）。
     * 线程安全：清理是幂等的，多次调用结果一致。
     */
    public void cleanupExpiredEntries(long windowSeconds) {
        Instant cutoff = clock.instant().minusSeconds(windowSeconds);
        store.cleanupExpired(cutoff);
    }

    private void validateRequest(MsgIdemRequest request) {
        if (request == null) {
            throw new MsgIdemException("NULL_INPUT", "Request cannot be null");
        }
        if (request.businessKey() == null || request.businessKey().isBlank()) {
            throw new MsgIdemException("NULL_INPUT", "businessKey is required");
        }
        if (request.deliveryId() == null || request.deliveryId().isBlank()) {
            throw new MsgIdemException("NULL_INPUT", "deliveryId is required");
        }

        MsgIdemConfig config = request.config() != null ? request.config() : MsgIdemConfig.defaultConfig();

        if (request.messageBody() != null && request.messageBody().length() > config.maxMessageSize()) {
            throw new MsgIdemException("MESSAGE_TOO_LARGE",
                    "Message body exceeds max size: " + config.maxMessageSize() + " bytes");
        }

        if (request.metadata() != null) {
            int metadataSize = request.metadata().entrySet().stream()
                    .mapToInt(e -> (e.getKey() != null ? e.getKey().length() : 0)
                            + (e.getValue() != null ? e.getValue().length() : 0))
                    .sum();
            if (metadataSize > config.maxMetadataSize()) {
                throw new MsgIdemException("METADATA_TOO_LARGE",
                        "Metadata exceeds max size: " + config.maxMetadataSize() + " bytes");
            }
        }

        if (!isValidBusinessKey(request.businessKey())) {
            throw new MsgIdemException("INVALID_BUSINESS_KEY",
                    "Invalid businessKey format, must match: " + BUSINESS_KEY_PATTERN.pattern());
        }
        if (!isValidDeliveryId(request.deliveryId())) {
            throw new MsgIdemException("INVALID_DELIVERY_ID",
                    "Invalid deliveryId format, must match: " + DELIVERY_ID_PATTERN.pattern());
        }
    }

    private MsgIdemResult evaluateState(
            StoreEntry entry,
            MsgIdemConfig config,
            Instant now,
            String compositeKey
    ) {
        Instant windowExpiry = entry.firstSeenAt().plusSeconds(config.windowSeconds());
        boolean windowExpired = now.isAfter(windowExpiry);

        if (windowExpired && entry.state() != MsgIdemState.DEAD_LETTER) {
            return new MsgIdemResult(
                    compositeKey,
                    MsgIdemState.DEAD_LETTER,
                    entry.firstSeenAt(),
                    entry.lastAttemptAt(),
                    entry.retryCount(),
                    0,
                    DeadLetterReason.WINDOW_OVERFLOW,
                    "Window expired after " + config.windowSeconds() + " seconds"
            );
        }

        return buildResult(entry, config, compositeKey);
    }

    private MsgIdemResult buildResult(StoreEntry entry, MsgIdemConfig config, String compositeKey) {
        int remaining = Math.max(0, config.maxRetryBudget() - entry.retryCount());

        MsgIdemState state = entry.state();
        if (state == MsgIdemState.SUCCESS && entry.retryCount() > 0) {
            state = MsgIdemState.DUPLICATE_SUCCESS;
        }

        return new MsgIdemResult(
                compositeKey,
                state,
                entry.firstSeenAt(),
                entry.lastAttemptAt(),
                entry.retryCount(),
                remaining,
                entry.deadLetterReason(),
                entry.lastErrorMessage()
        );
    }

    private String hashSha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new MsgIdemException("ALGORITHM_ERROR", "SHA-256 not available", e);
        }
    }
}
