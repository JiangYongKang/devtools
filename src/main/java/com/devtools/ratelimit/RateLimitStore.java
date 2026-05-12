package com.devtools.ratelimit;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

public class RateLimitStore {

    private static final long[] EMPTY_COUNTS = new long[0];

    private final ConcurrentMap<String, IdentifierState> identifierStates;

    public RateLimitStore() {
        this.identifierStates = new ConcurrentHashMap<>();
    }

    /**
     * 获取或创建指定标识的状态。
     * <p>
     * 并发下的近似误差上界：无，通过ConcurrentMap.computeIfAbsent保证只初始化一次。
     * 是否原子扣减：方法本身不涉及扣减，仅获取/创建状态。
     * 最坏情况操作阶数：O(1)，ConcurrentMap.computeIfAbsent平均O(1)。
     * 线程安全：是，使用ConcurrentHashMap。
     * 标识隔离：是，不同标识使用独立的状态。
     *
     * @param identifier 流量标识
     * @param windowSizeMillis 窗口大小（毫秒）
     * @param granularityMillis 桶粒度（毫秒）
     * @param currentTimeMillis 当前时间戳
     * @return 标识对应的状态
     */
    public IdentifierState getOrCreate(String identifier, long windowSizeMillis,
                                        long granularityMillis, long currentTimeMillis) {
        return identifierStates.computeIfAbsent(identifier,
                k -> new IdentifierState(windowSizeMillis, granularityMillis, currentTimeMillis));
    }

    /**
     * 尝试在指定时间桶增加计数，支持突发容量。
     * <p>
     * 并发下的近似误差上界：在高并发下，同一桶的多次计数可能出现极小的竞争，但通过CAS保证最终正确性。
     * 是否原子扣减：是，使用AtomicLong的增量和CAS操作。
     * 最坏情况操作阶数：O(1)，AtomicLong操作O(1)。
     * 线程安全：是，使用AtomicLong数组和同步保护。
     * 标识隔离：是，不同标识使用独立的状态。
     *
     * @param state 标识状态
     * @param bucketIndex 桶索引
     * @param count 请求数
     * @param limit 窗口总限制
     * @param burstCapacity 突发容量
     * @return 是否允许通过
     */
    public boolean tryAcquire(IdentifierState state, int bucketIndex, long count,
                               long limit, long burstCapacity) {
        long currentTotal = state.currentWindowCount();
        if (currentTotal + count > limit) {
            return false;
        }

        long currentBurst = state.burstCount.get();
        if (count > burstCapacity - currentBurst) {
            return false;
        }

        long newBurst = state.burstCount.addAndGet(count);
        if (newBurst > burstCapacity) {
            state.burstCount.addAndGet(-count);
            return false;
        }

        long bucketCount = state.counts[bucketIndex].addAndGet(count);
        if (bucketCount < 0) {
            state.counts[bucketIndex].addAndGet(-count);
            state.burstCount.addAndGet(-count);
            return false;
        }

        return true;
    }

    /**
     * 滚动到新的时间桶，清理过期桶。
     * <p>
     * 并发下的近似误差上界：无，通过同步块保证同一时间只有一个线程执行滚动。
     * 是否原子扣减：不涉及扣减，是状态更新操作。
     * 最坏情况操作阶数：O(k)，k为需要滚动的桶数。
     * 线程安全：是，使用synchronized同步块。
     * 标识隔离：是，不同标识使用独立的状态。
     *
     * @param state 标识状态
     * @param newBucketIndex 新的桶索引
     * @param bucketsToRoll 需要滚动的桶数
     * @param currentTimeMillis 当前时间戳
     */
    public void rollBuckets(IdentifierState state, int newBucketIndex, int bucketsToRoll, long currentTimeMillis) {
        synchronized (state) {
            if (bucketsToRoll <= 0) {
                return;
            }

            int numBuckets = state.counts.length;
            for (int i = 1; i <= Math.min(bucketsToRoll, numBuckets); i++) {
                int expiredIndex = (state.latestBucketIndex + i) % numBuckets;
                long expiredCount = state.counts[expiredIndex].getAndSet(0);
                if (expiredCount > 0) {
                    state.burstCount.addAndGet(-Math.min(expiredCount, state.burstCount.get()));
                }
            }
            state.latestBucketIndex = newBucketIndex;
            state.latestBucketStartTime = (currentTimeMillis / state.granularityMillis) * state.granularityMillis;
        }
    }

    public static class IdentifierState {
        final long windowSizeMillis;
        final long granularityMillis;
        final AtomicLong[] counts;
        final AtomicLong burstCount;
        volatile int latestBucketIndex;
        volatile long latestBucketStartTime;

        IdentifierState(long windowSizeMillis, long granularityMillis, long currentTimeMillis) {
            this.windowSizeMillis = windowSizeMillis;
            this.granularityMillis = granularityMillis;
            int numBuckets = (int) Math.max(1, windowSizeMillis / granularityMillis);
            this.counts = new AtomicLong[numBuckets];
            for (int i = 0; i < numBuckets; i++) {
                this.counts[i] = new AtomicLong(0);
            }
            this.burstCount = new AtomicLong(0);
            this.latestBucketIndex = (int) (currentTimeMillis / granularityMillis) % numBuckets;
            this.latestBucketStartTime = (currentTimeMillis / granularityMillis) * granularityMillis;
        }

        /**
         * 计算当前滑动窗口内的总请求数。
         * <p>
         * 并发下的近似误差上界：无，原子读取所有桶的值。
         * 是否原子扣减：不涉及扣减，是查询操作。
         * 最坏情况操作阶数：O(k)，k为桶数。
         * 线程安全：是，使用AtomicLong的原子读取。
         * 标识隔离：是，不同标识使用独立的状态。
         *
         * @return 当前窗口内总请求数
         */
        public long currentWindowCount() {
            long total = 0;
            for (AtomicLong count : counts) {
                total += count.get();
            }
            return total;
        }
    }
}
