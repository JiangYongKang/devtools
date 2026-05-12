package com.devtools.ratelimit;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class RateLimitService {

    private static final String ERROR_CODE_NULL_IDENTIFIER = "NULL_IDENTIFIER";
    private static final String ERROR_CODE_NULL_WINDOW_SIZE = "NULL_WINDOW_SIZE";
    private static final String ERROR_CODE_NULL_LIMIT = "NULL_LIMIT";
    private static final String ERROR_CODE_NULL_BURST = "NULL_BURST";
    private static final String ERROR_CODE_INVALID_IDENTIFIER = "INVALID_IDENTIFIER";
    private static final String ERROR_CODE_IDENTIFIER_TOO_LONG = "IDENTIFIER_TOO_LONG";
    private static final String ERROR_CODE_INVALID_WINDOW_SIZE = "INVALID_WINDOW_SIZE";
    private static final String ERROR_CODE_INVALID_LIMIT = "INVALID_LIMIT";
    private static final String ERROR_CODE_INVALID_BURST = "INVALID_BURST";
    private static final String ERROR_CODE_INVALID_REQUEST_COUNT = "INVALID_REQUEST_COUNT";
    private static final String ERROR_CODE_BURST_EXCEEDS_LIMIT = "BURST_EXCEEDS_LIMIT";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_STORAGE_FAILURE = "STORAGE_FAILURE";

    public static final int MAX_IDENTIFIER_LENGTH = 128;
    public static final long MIN_WINDOW_SIZE_SECONDS = 1L;
    public static final long MAX_WINDOW_SIZE_SECONDS = 3600L;
    public static final long MIN_LIMIT = 1L;
    public static final long MAX_LIMIT = 1_000_000_000L;
    public static final int MAX_BATCH_SIZE = 50;
    public static final long DEFAULT_GRANULARITY_MILLIS = 1000L;

    private static final Pattern IDENTIFIER_PATTERN = Pattern.compile("^[a-zA-Z0-9_.-]+$");

    private final RateLimitStore store;
    private final ClockSource clockSource;

    public RateLimitService() {
        this.store = new RateLimitStore();
        this.clockSource = new SystemClockSource();
    }

    public RateLimitService(RateLimitStore store, ClockSource clockSource) {
        this.store = store;
        this.clockSource = clockSource;
    }

    /**
     * 执行单个限流判定。
     * <p>
     * 并发下的近似误差上界：滑动窗口在高并发下可能有小于一个粒度桶的误差，通常小于1秒。
     * 是否原子扣减：是，使用AtomicLong保证原子性。
     * 最坏情况操作阶数：O(k)，k为桶数（滚动窗口时），通常为O(1)。
     * 线程安全：是，所有状态操作使用并发安全的容器和原子类。
     * 标识隔离：是，不同标识使用独立的状态。
     *
     * @param request 限流请求
     * @return 限流结果
     */
    public RateLimitResult acquire(RateLimitRequest request) {
        validateRequest(request);

        String identifier = request.identifier();
        long windowSizeMillis = request.windowSizeSeconds() * 1000L;
        long limit = request.limitPerWindow();
        long burstCapacity = request.burstCapacity();
        long requestCount = request.requestCount() != null ? request.requestCount() : 1L;
        long currentTimeMillis = clockSource.millis();

        RateLimitStore.IdentifierState state = store.getOrCreate(
                identifier, windowSizeMillis, DEFAULT_GRANULARITY_MILLIS, currentTimeMillis);

        int currentBucketIndex = calculateBucketIndex(currentTimeMillis, DEFAULT_GRANULARITY_MILLIS,
                state.counts.length);
        int bucketsToRoll = calculateBucketsToRoll(state.latestBucketStartTime, currentTimeMillis,
                DEFAULT_GRANULARITY_MILLIS, state.counts.length);

        if (bucketsToRoll > 0) {
            store.rollBuckets(state, currentBucketIndex, bucketsToRoll, currentTimeMillis);
        }

        boolean allowed = store.tryAcquire(state, currentBucketIndex, requestCount, limit, burstCapacity);
        long usedInWindow = state.currentWindowCount();
        long remainingLimit = Math.max(0L, limit - usedInWindow);
        long burstRemaining = Math.max(0L, burstCapacity - state.burstCount.get());

        if (!allowed) {
            usedInWindow = state.currentWindowCount();
            remainingLimit = Math.max(0L, limit - usedInWindow);
            burstRemaining = Math.max(0L, burstCapacity - state.burstCount.get());
        }

        return new RateLimitResult(
                identifier,
                allowed,
                remainingLimit,
                request.windowSizeSeconds(),
                limit,
                usedInWindow,
                burstRemaining
        );
    }

    /**
     * 执行批量限流判定。
     * <p>
     * 并发下的近似误差上界：同单个请求，批量内各标识独立判定。
     * 是否原子扣减：是，每个请求独立执行原子扣减。
     * 最坏情况操作阶数：O(n*k)，n为批量大小，k为桶数。
     * 线程安全：是，各请求独立操作。
     * 标识隔离：是，不同标识使用独立的状态。
     *
     * @param batchRequest 批量限流请求
     * @return 批量限流结果
     */
    public RateLimitBatchResult acquireBatch(RateLimitBatchRequest batchRequest) {
        if (batchRequest == null || batchRequest.requests() == null) {
            throw new RateLimitException(ERROR_CODE_STORAGE_FAILURE, "Batch request is null");
        }

        List<RateLimitRequest> requests = batchRequest.requests();
        if (requests.size() > MAX_BATCH_SIZE) {
            throw new RateLimitException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size exceeds maximum: " + MAX_BATCH_SIZE);
        }

        List<RateLimitResult> results = new ArrayList<>(requests.size());
        for (RateLimitRequest request : requests) {
            results.add(acquire(request));
        }

        return new RateLimitBatchResult(results);
    }

    /**
     * 验证请求参数合法性。
     * <p>
     * 并发下的近似误差上界：无，纯参数校验。
     * 是否原子扣减：不涉及扣减。
     * 最坏情况操作阶数：O(1)。
     * 线程安全：是，无状态操作。
     * 标识隔离：不涉及。
     */
    private void validateRequest(RateLimitRequest request) {
        if (request == null) {
            throw new RateLimitException(ERROR_CODE_STORAGE_FAILURE, "Request is null");
        }

        String identifier = request.identifier();
        if (identifier == null) {
            throw new RateLimitException(ERROR_CODE_NULL_IDENTIFIER, "Identifier cannot be null");
        }

        if (identifier.length() > MAX_IDENTIFIER_LENGTH) {
            throw new RateLimitException(ERROR_CODE_IDENTIFIER_TOO_LONG,
                    "Identifier length exceeds maximum (" + MAX_IDENTIFIER_LENGTH + "): " + identifier.length());
        }

        if (!IDENTIFIER_PATTERN.matcher(identifier).matches()) {
            throw new RateLimitException(ERROR_CODE_INVALID_IDENTIFIER,
                    "Identifier contains invalid characters, only [a-zA-Z0-9_.-] allowed: " + identifier);
        }

        if (request.windowSizeSeconds() == null) {
            throw new RateLimitException(ERROR_CODE_NULL_WINDOW_SIZE, "Window size cannot be null");
        }

        if (request.windowSizeSeconds() < MIN_WINDOW_SIZE_SECONDS ||
                request.windowSizeSeconds() > MAX_WINDOW_SIZE_SECONDS) {
            throw new RateLimitException(ERROR_CODE_INVALID_WINDOW_SIZE,
                    "Window size must be between " + MIN_WINDOW_SIZE_SECONDS +
                            " and " + MAX_WINDOW_SIZE_SECONDS + " seconds: " + request.windowSizeSeconds());
        }

        if (request.limitPerWindow() == null) {
            throw new RateLimitException(ERROR_CODE_NULL_LIMIT, "Limit cannot be null");
        }

        if (request.limitPerWindow() < MIN_LIMIT || request.limitPerWindow() > MAX_LIMIT) {
            throw new RateLimitException(ERROR_CODE_INVALID_LIMIT,
                    "Limit must be between " + MIN_LIMIT + " and " + MAX_LIMIT + ": " + request.limitPerWindow());
        }

        if (request.burstCapacity() == null) {
            throw new RateLimitException(ERROR_CODE_NULL_BURST, "Burst capacity cannot be null");
        }

        if (request.burstCapacity() < 1L || request.burstCapacity() > request.limitPerWindow()) {
            throw new RateLimitException(ERROR_CODE_INVALID_BURST,
                    "Burst capacity must be between 1 and limitPerWindow (" +
                            request.limitPerWindow() + "): " + request.burstCapacity());
        }

        if (request.requestCount() != null && request.requestCount() < 1L) {
            throw new RateLimitException(ERROR_CODE_INVALID_REQUEST_COUNT,
                    "Request count must be positive: " + request.requestCount());
        }
    }

    /**
     * 计算当前时间对应的桶索引。
     * <p>
     * 时间桶对齐规则：从Unix Epoch（1970-01-01 00:00:00 UTC）开始，
     * 以granularityMillis为步长对齐，取模bucketCount得到索引。
     * 该方法与DOC中描述的对齐规则完全一致。
     *
     * @param currentTimeMillis 当前时间戳（毫秒）
     * @param granularityMillis 桶粒度（毫秒）
     * @param bucketCount 总桶数
     * @return 桶索引
     */
    static int calculateBucketIndex(long currentTimeMillis, long granularityMillis, int bucketCount) {
        long bucketNumber = currentTimeMillis / granularityMillis;
        return (int) (bucketNumber % bucketCount);
    }

    /**
     * 计算需要滚动的桶数。
     * <p>
     * 并发下的近似误差上界：无，纯数学计算。
     * 是否原子扣减：不涉及扣减，是状态更新辅助计算。
     * 最坏情况操作阶数：O(1)。
     * 线程安全：是，无状态操作。
     * 标识隔离：不涉及。
     *
     * @param latestBucketStartTime 最近使用的桶起始时间（毫秒）
     * @param currentTimeMillis 当前时间戳（毫秒）
     * @param granularityMillis 桶粒度（毫秒）
     * @param bucketCount 总桶数
     * @return 需要滚动的桶数（最大不超过 bucketCount）
     */
    static int calculateBucketsToRoll(long latestBucketStartTime, long currentTimeMillis,
                                       long granularityMillis, int bucketCount) {
        long latestBucketNumber = latestBucketStartTime / granularityMillis;
        long currentBucketNumber = currentTimeMillis / granularityMillis;
        if (currentBucketNumber <= latestBucketNumber) {
            return 0;
        }
        long diff = currentBucketNumber - latestBucketNumber;
        return (int) Math.min(diff, bucketCount);
    }

    public static int getMaxIdentifierLength() {
        return MAX_IDENTIFIER_LENGTH;
    }

    public static long getMinWindowSizeSeconds() {
        return MIN_WINDOW_SIZE_SECONDS;
    }

    public static long getMaxWindowSizeSeconds() {
        return MAX_WINDOW_SIZE_SECONDS;
    }

    public static long getMinLimit() {
        return MIN_LIMIT;
    }

    public static long getMaxLimit() {
        return MAX_LIMIT;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static long getDefaultGranularityMillis() {
        return DEFAULT_GRANULARITY_MILLIS;
    }

    static Pattern getIdentifierPattern() {
        return IDENTIFIER_PATTERN;
    }
}
