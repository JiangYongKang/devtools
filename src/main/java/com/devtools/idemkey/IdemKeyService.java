package com.devtools.idemkey;

import com.devtools.idemkey.store.IdemKeyStore;
import com.devtools.idemkey.store.InMemoryIdemKeyStore;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class IdemKeyService {

    public static final int IDEM_KEY_LENGTH = 64;
    public static final int MAX_KEY_MATERIAL_LENGTH = 4096;
    public static final int DEFAULT_MAX_ENTRIES = 10000;
    public static final long DEFAULT_WINDOW_SECONDS = 60;

    private static final Pattern IDEM_KEY_PATTERN = Pattern.compile("^[a-f0-9]{64}$");

    private final IdemKeyStore store;
    private final Clock clock;

    public IdemKeyService() {
        this(new InMemoryIdemKeyStore(), Clock.systemUTC());
    }

    public IdemKeyService(IdemKeyStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public IdemKeyStore getStore() {
        return store;
    }

    public Clock getClock() {
        return clock;
    }

    /**
     * 生成幂等键。
     * Compare-and-Set 等价语义：纯计算操作，无存储写入，无 CAS 语义。
     * 时钟回拨假设：不依赖时钟，仅基于输入材料计算。
     * 最坏情况存储写入次数：0 次，仅 CPU 计算。
     * 线程安全：纯函数计算，无共享状态，线程安全。
     * 多实例脑裂风险：相同输入产生相同输出，无状态，无风险。
     */
    public String generateKey(List<String> keyMaterials, IdemKeyAlgorithm algorithm) {
        if (keyMaterials == null || keyMaterials.isEmpty()) {
            throw new IdemKeyException("NULL_INPUT", "keyMaterials cannot be null or empty");
        }

        IdemKeyAlgorithm algo = algorithm != null ? algorithm : IdemKeyAlgorithm.SHA256_HEX;

        for (String material : keyMaterials) {
            if (material == null) {
                throw new IdemKeyException("NULL_INPUT", "keyMaterial cannot be null");
            }
            if (material.length() > MAX_KEY_MATERIAL_LENGTH) {
                throw new IdemKeyException("INVALID_KEY_MATERIAL",
                        "keyMaterial exceeds maximum length: " + MAX_KEY_MATERIAL_LENGTH);
            }
        }

        String combined = String.join("|", keyMaterials);

        return switch (algo) {
            case SHA256_HEX -> hashSha256(combined);
            case MD5_HEX -> hashMd5(combined);
            case RAW -> {
                if (combined.length() > IDEM_KEY_LENGTH) {
                    throw new IdemKeyException("INVALID_KEY_MATERIAL",
                            "RAW mode requires combined material <= " + IDEM_KEY_LENGTH + " chars");
                }
                if (!IDEM_KEY_PATTERN.matcher(combined).matches()) {
                    throw new IdemKeyException("INVALID_KEY_MATERIAL",
                            "RAW mode requires lowercase hex string of 64 chars");
                }
                yield combined;
            }
        };
    }

    /**
     * 校验幂等键格式是否合法。
     * Compare-and-Set 等价语义：纯验证操作，无存储写入。
     * 时钟回拨假设：不依赖时钟。
     * 最坏情况存储写入次数：0 次。
     * 线程安全：正则匹配无状态，线程安全。
     * 多实例脑裂风险：无，纯本地验证。
     */
    public boolean isValidKeyFormat(String idemKey) {
        if (idemKey == null) {
            return false;
        }
        return IDEM_KEY_PATTERN.matcher(idemKey).matches();
    }

    /**
     * 执行幂等校验（核心去重状态机）。
     * Compare-and-Set 等价语义：委托 store.tryAcquire 实现 CAS 语义，
     * 首次提交原子写入成功，重复提交返回已有状态。
     * 时钟回拨假设：使用 clock.instant() 获取当前时间，
     * 若时钟回拨导致 now < firstSeenAt，视为未过期（防止重复提交被错误放行）。
     * 最坏情况存储写入次数：1 次（首次成功），内部 cleanup 可能额外 N 次。
     * 线程安全：依赖 store 实现的线程安全性，InMemoryIdemKeyStore 使用 ConcurrentHashMap。
     * 多实例脑裂风险：内存存储仅限单实例；多实例需使用 Redis SETNX 等强一致原子操作。
     */
    public IdemKeyResult checkAndSet(IdemKeyRequest request) {
        if (request == null) {
            throw new IdemKeyException("NULL_INPUT", "Request cannot be null");
        }

        String idemKey = generateKey(request.keyMaterials(), request.algorithm());
        long windowSeconds = request.getWindowSecondsOrDefault();
        int maxEntries = request.getMaxEntriesOrDefault();
        Instant now = clock.instant();

        IdemKeyStore.StoreResult storeResult = store.tryAcquire(idemKey, now, windowSeconds, maxEntries);

        IdemKeyState state;
        Instant firstSeenAt;

        switch (storeResult.state()) {
            case ACQUIRED, EXPIRED_AND_ACQUIRED -> {
                state = IdemKeyState.ACCEPTED;
                firstSeenAt = storeResult.firstSeenAt();
            }
            case DUPLICATE -> {
                state = IdemKeyState.DUPLICATE;
                firstSeenAt = storeResult.firstSeenAt();
            }
            case WINDOW_FULL -> {
                throw new IdemKeyException("WINDOW_FULL",
                        "Window is full, maxEntries=" + maxEntries);
            }
            case STORE_FAILURE -> {
                throw new IdemKeyException("STORE_FAILURE", "Storage operation failed");
            }
            default -> throw new IdemKeyException("STORE_FAILURE", "Unknown store state");
        }

        long remainingSeconds = calculateRemainingSeconds(firstSeenAt, now, windowSeconds);

        return new IdemKeyResult(idemKey, state, firstSeenAt, now, remainingSeconds);
    }

    /**
     * 使用预生成的幂等键执行校验。
     * Compare-and-Set 等价语义：与 checkAndSet 相同，委托 store.tryAcquire。
     * 时钟回拨假设：同 checkAndSet。
     * 最坏情况存储写入次数：同 checkAndSet。
     * 线程安全：同 checkAndSet。
     * 多实例脑裂风险：同 checkAndSet。
     */
    public IdemKeyResult checkAndSetWithKey(String idemKey, long windowSeconds, Integer maxEntries) {
        if (!isValidKeyFormat(idemKey)) {
            throw new IdemKeyException("INVALID_KEY",
                    "IdemKey must be 64-char lowercase hex, got: " + (idemKey != null ? idemKey : "null"));
        }

        long window = windowSeconds > 0 ? windowSeconds : DEFAULT_WINDOW_SECONDS;
        int max = maxEntries != null ? maxEntries : DEFAULT_MAX_ENTRIES;
        Instant now = clock.instant();

        IdemKeyStore.StoreResult storeResult = store.tryAcquire(idemKey, now, window, max);

        IdemKeyState state;
        Instant firstSeenAt;

        switch (storeResult.state()) {
            case ACQUIRED, EXPIRED_AND_ACQUIRED -> {
                state = IdemKeyState.ACCEPTED;
                firstSeenAt = storeResult.firstSeenAt();
            }
            case DUPLICATE -> {
                state = IdemKeyState.DUPLICATE;
                firstSeenAt = storeResult.firstSeenAt();
            }
            case WINDOW_FULL -> {
                throw new IdemKeyException("WINDOW_FULL",
                        "Window is full, maxEntries=" + max);
            }
            case STORE_FAILURE -> {
                throw new IdemKeyException("STORE_FAILURE", "Storage operation failed");
            }
            default -> throw new IdemKeyException("STORE_FAILURE", "Unknown store state");
        }

        long remainingSeconds = calculateRemainingSeconds(firstSeenAt, now, window);

        return new IdemKeyResult(idemKey, state, firstSeenAt, now, remainingSeconds);
    }

    /**
     * 查询幂等键状态（不影响状态）。
     * Compare-and-Set 等价语义：仅读取，不修改。
     * 时钟回拨假设：使用传入的 now 与存储时间比较。
     * 最坏情况存储写入次数：0 次。
     * 线程安全：只读操作。
     * 多实例脑裂风险：依赖存储一致性。
     */
    public IdemKeyState queryState(String idemKey, long windowSeconds) {
        if (!isValidKeyFormat(idemKey)) {
            return IdemKeyState.INVALID_KEY;
        }
        Instant now = clock.instant();
        long window = windowSeconds > 0 ? windowSeconds : DEFAULT_WINDOW_SECONDS;

        return store.query(idemKey, now)
                .map(entry -> {
                    Instant expireAt = entry.firstSeenAt().plusSeconds(window);
                    return now.isAfter(expireAt) ? IdemKeyState.EXPIRED : IdemKeyState.DUPLICATE;
                })
                .orElse(IdemKeyState.ACCEPTED);
    }

    private long calculateRemainingSeconds(Instant firstSeenAt, Instant now, long windowSeconds) {
        Instant expireAt = firstSeenAt.plusSeconds(windowSeconds);
        if (now.isAfter(expireAt)) {
            return 0;
        }
        return java.time.Duration.between(now, expireAt).getSeconds();
    }

    private String hashSha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IdemKeyException("ALGORITHM_ERROR", "SHA-256 not available");
        }
    }

    private String hashMd5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            String hex = HexFormat.of().formatHex(digest);
            return hex + "0".repeat(IDEM_KEY_LENGTH - hex.length());
        } catch (NoSuchAlgorithmException e) {
            throw new IdemKeyException("ALGORITHM_ERROR", "MD5 not available");
        }
    }
}
