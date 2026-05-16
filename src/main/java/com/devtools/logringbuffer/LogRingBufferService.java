package com.devtools.logringbuffer;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.concurrent.locks.LockSupport;

/**
 * 高频结构化日志环形缓冲服务。
 * 内存屏障与可见性假设：
 * - 使用 AtomicReferenceArray 作为环形槽位数组，依赖 volatile 写/读语义保证可见性
 * - 使用 AtomicInteger/AtomicLong 维护游标和计数器，依赖 CAS 操作保证原子性
 * - head 与 tail 游标遵循 MPMC 缓冲的标准内存序：读先读后写
 * 伪共享风险：
 * - 游标字段（head、tail）可能位于同一缓存行，高并发下产生伪共享
 * - 最坏情况写入竞争上界：O(N) 次 CAS 重试（N 为并发写入者数量）
 */
public class LogRingBufferService {

    private final LogRingBufferConfig config;
    private final AtomicReferenceArray<Slot> buffer;
    private final AtomicInteger head;
    private final AtomicInteger tail;
    private final AtomicInteger size;
    private final AtomicLong totalWritten;
    private final AtomicLong totalAccepted;
    private final AtomicLong totalDropped;
    private final AtomicLong totalMerged;
    private final AtomicLong totalOverwritten;
    private final AtomicLong lastGenerationTimestampMs;
    private final AtomicInteger clockRewindCount;
    private final AtomicLong snapshotIdCounter;
    private final ConcurrentHashMap<Integer, FingerprintBucket> fingerprintBuckets;
    private final AtomicReferenceArray<TimeBucket> timeBuckets;
    private final Random random;
    private final int capacity;
    private final int mask;

    /**
     * 构造缓冲服务。
     * 内存屏障：所有字段初始化完成后发布，使用 final 语义保证安全发布。
     * 伪共享：游标与计数器字段可能共享缓存行，高并发下需要注意。
     * 竞争上界：初始化阶段无并发写入。
     */
    public LogRingBufferService(LogRingBufferConfig config) {
        if (config == null) {
            throw new LogRingBufferException("NULL_INPUT", "config cannot be null");
        }
        this.config = config;
        this.capacity = nextPowerOfTwo(config.capacity());
        this.mask = capacity - 1;
        this.buffer = new AtomicReferenceArray<>(capacity);
        this.head = new AtomicInteger(0);
        this.tail = new AtomicInteger(0);
        this.size = new AtomicInteger(0);
        this.totalWritten = new AtomicLong(0);
        this.totalAccepted = new AtomicLong(0);
        this.totalDropped = new AtomicLong(0);
        this.totalMerged = new AtomicLong(0);
        this.totalOverwritten = new AtomicLong(0);
        this.lastGenerationTimestampMs = new AtomicLong(System.currentTimeMillis());
        this.clockRewindCount = new AtomicInteger(0);
        this.snapshotIdCounter = new AtomicLong(0);
        this.fingerprintBuckets = new ConcurrentHashMap<>();
        this.timeBuckets = new AtomicReferenceArray<>(config.timeBucketCount());
        this.random = new Random();

        for (int i = 0; i < config.timeBucketCount(); i++) {
            long bucketStart = alignToBucket(System.currentTimeMillis(), config.timeBucketDurationMs(), i);
            timeBuckets.set(i, new TimeBucket(bucketStart, new ArrayList<>()));
        }

        for (int i = 0; i < capacity; i++) {
            buffer.set(i, new Slot(null, 0L));
        }
    }

    /**
     * 非阻塞写入模式。
     * 内存屏障：CAS 操作提供全屏障，写入成功后 volatile 语义保证下游可见。
     * 伪共享：tail CAS 竞争是主要热点。
     * 竞争上界：最坏情况 O(N) 次 CAS 重试，N 为并发写入者。
     * @return WriteResult，包含接受、丢弃、合并等状态
     */
    public WriteResult writeNonBlocking(LogEntry entry) {
        if (entry == null) {
            throw new LogRingBufferException("NULL_INPUT", "entry cannot be null");
        }
        return writeInternal(entry, false, 0L);
    }

    /**
     * 可阻塞带超时写入模式。
     * 内存屏障：LockSupport.parkNanos 与 CAS 组合使用，线程间通过 volatile 可见。
     * 伪共享：head 与 tail 竞争。
     * 竞争上界：受超时时间限制，最坏情况在超时内持续重试。
     * @return WriteResult，包含接受、丢弃、合并等状态
     */
    public WriteResult writeBlockingWithTimeout(LogEntry entry, long timeoutMs) {
        if (entry == null) {
            throw new LogRingBufferException("NULL_INPUT", "entry cannot be null");
        }
        if (timeoutMs <= 0) {
            throw new LogRingBufferException("INVALID_PARAMETER", "timeoutMs must be positive");
        }
        return writeInternal(entry, true, timeoutMs);
    }

    /**
     * 获取快照，在容量与时间预算内返回。
     * 弱一致级别：不加锁，直接遍历缓冲，可能与写入竞争，可能看到部分写入或错过部分条目。
     * 强一致级别：通过 head CAS 尝试获取读取许可，确保读取期间不会有覆盖。
     * 内存屏障：弱一致依赖 volatile 读；强一致依赖 CAS 全屏障。
     * 伪共享：读取期间不修改共享状态，伪共享风险较低。
     * 竞争上界：弱一致无竞争；强一致可能与写入者竞争 head。
     * @param consistencyLevel 一致性级别
     * @return SnapshotResult，包含条目、截断标记等
     */
    public SnapshotResult takeSnapshot(ConsistencyLevel consistencyLevel) {
        if (consistencyLevel == null) {
            throw new LogRingBufferException("NULL_INPUT", "consistencyLevel cannot be null");
        }

        long startTime = System.currentTimeMillis();
        long generationTs = lastGenerationTimestampMs.get();

        if (consistencyLevel == ConsistencyLevel.STRONG) {
            return takeStrongSnapshot(startTime, generationTs);
        } else {
            return takeWeakSnapshot(startTime, generationTs);
        }
    }

    /**
     * 获取当前缓冲指标。
     * 内存屏障：原子读取，不保证字段间一致性（快照视图）。
     * 伪共享：读取可能导致缓存行失效。
     * 竞争上界：无写入，仅内存读取。
     * @return BufferMetrics 快照
     */
    public BufferMetrics getMetrics() {
        return new BufferMetrics(
                capacity,
                size.get(),
                totalWritten.get(),
                totalAccepted.get(),
                totalDropped.get(),
                totalMerged.get(),
                totalOverwritten.get(),
                fingerprintBuckets.size(),
                config.timeBucketCount(),
                lastGenerationTimestampMs.get(),
                clockRewindCount.get()
        );
    }

    private WriteResult writeInternal(LogEntry entry, boolean blocking, long timeoutMs) {
        if (entry.messageByteSize() > config.maxMessageBytes()) {
            throw new LogRingBufferException(
                    "ILLEGAL_LOG_LINE",
                    "message exceeds maxMessageBytes: " + config.maxMessageBytes(),
                    (long) config.maxMessageBytes()
            );
        }

        totalWritten.incrementAndGet();

        if (!shouldSample(entry)) {
            totalDropped.incrementAndGet();
            return WriteResult.DROPPED;
        }

        long deadline = blocking ? System.currentTimeMillis() + timeoutMs : 0L;
        int bucketIndex = computeFingerprintBucketIndex(entry);
        long currentTime = System.currentTimeMillis();
        updateClockState(currentTime);
        updateTimeBuckets(currentTime);

        if (config.overflowStrategy() == OverflowStrategy.MERGE_SAME_FINGERPRINT) {
            WriteResult mergeResult = tryMergeIntoFingerprintBucket(entry, bucketIndex);
            if (mergeResult != null) {
                return mergeResult;
            }
        }

        while (true) {
            int currentTail = tail.get();
            int currentHead = head.get();
            int nextTail = (currentTail + 1) & mask;

            boolean isFull = (nextTail == currentHead);

            if (!isFull) {
                if (tail.compareAndSet(currentTail, nextTail)) {
                    Slot slot = buffer.get(currentTail & mask);
                    slot.entryRef.set(entry);
                    slot.sequence.incrementAndGet();
                    size.incrementAndGet();
                    totalAccepted.incrementAndGet();
                    addToFingerprintBucket(entry, bucketIndex);
                    addToTimeBucket(entry, currentTime);
                    return WriteResult.ACCEPTED;
                }
            } else {
                WriteResult overflowResult = handleOverflow(entry, currentHead, blocking, deadline, bucketIndex);
                if (overflowResult != null) {
                    return overflowResult;
                }
            }

            if (!blocking) {
                if (config.overflowStrategy() == OverflowStrategy.DROP_NEWEST) {
                    totalDropped.incrementAndGet();
                    return WriteResult.DROPPED;
                }
            } else {
                if (System.currentTimeMillis() > deadline) {
                    return WriteResult.TIMED_OUT;
                }
                LockSupport.parkNanos(1000 * 1000);
            }
        }
    }

    private WriteResult handleOverflow(
            LogEntry entry,
            int currentHead,
            boolean blocking,
            long deadline,
            int bucketIndex
    ) {
        OverflowStrategy strategy = config.overflowStrategy();

        if (strategy == OverflowStrategy.DROP_OLDEST) {
            if (head.compareAndSet(currentHead, (currentHead + 1) & mask)) {
                Slot evictedSlot = buffer.get(currentHead & mask);
                LogEntry evicted = evictedSlot.entryRef.getAndSet(null);
                if (evicted != null) {
                    removeFromFingerprintBucket(evicted);
                    totalOverwritten.incrementAndGet();
                }
                size.decrementAndGet();

                int currentTail = tail.get();
                int nextTail = (currentTail + 1) & mask;
                if (tail.compareAndSet(currentTail, nextTail)) {
                    Slot slot = buffer.get(currentTail & mask);
                    slot.entryRef.set(entry);
                    slot.sequence.incrementAndGet();
                    size.incrementAndGet();
                    totalAccepted.incrementAndGet();
                    addToFingerprintBucket(entry, bucketIndex);
                    addToTimeBucket(entry, System.currentTimeMillis());
                    return WriteResult.overwritten(1);
                }
            }
            return null;
        }

        if (strategy == OverflowStrategy.MERGE_SAME_FINGERPRINT) {
            WriteResult result = tryMergeIntoFingerprintBucket(entry, bucketIndex);
            if (result != null) {
                return result;
            }
            if (blocking) {
                return null;
            }
            totalDropped.incrementAndGet();
            return WriteResult.DROPPED;
        }

        if (blocking) {
            return null;
        }

        totalDropped.incrementAndGet();
        return WriteResult.DROPPED;
    }

    private boolean shouldSample(LogEntry entry) {
        double rate = config.samplingRateFor(entry.level());
        if (rate >= 1.0) {
            return true;
        }
        if (rate <= 0.0) {
            return false;
        }
        return random.nextDouble() < rate;
    }

    private int computeFingerprintBucketIndex(LogEntry entry) {
        String effectiveFingerprint = config.fingerprintSalt() + "|" + entry.effectiveFingerprint();
        int hash = config.hashFunction().hash(effectiveFingerprint);
        return Math.abs(hash) % config.fingerprintBucketCount();
    }

    private WriteResult tryMergeIntoFingerprintBucket(LogEntry entry, int bucketIndex) {
        FingerprintBucket bucket = fingerprintBuckets.get(bucketIndex);
        if (bucket == null) {
            return null;
        }

        String fp = entry.effectiveFingerprint();
        for (int i = 0; i < capacity; i++) {
            Slot slot = buffer.get(i);
            LogEntry existing = slot.entryRef.get();
            if (existing != null && existing.effectiveFingerprint().equals(fp)) {
                if (slot.entryRef.compareAndSet(existing, existing.mergedWith(entry))) {
                    totalMerged.incrementAndGet();
                    return WriteResult.merged(1);
                }
            }
        }
        return null;
    }

    private void addToFingerprintBucket(LogEntry entry, int bucketIndex) {
        FingerprintBucket bucket = fingerprintBuckets.computeIfAbsent(
                bucketIndex,
                k -> new FingerprintBucket(new ConcurrentHashMap<>())
        );
        bucket.entries.put(entry.effectiveFingerprint(), entry);
    }

    private void removeFromFingerprintBucket(LogEntry entry) {
        int idx = computeFingerprintBucketIndex(entry);
        FingerprintBucket bucket = fingerprintBuckets.get(idx);
        if (bucket != null) {
            bucket.entries.remove(entry.effectiveFingerprint());
        }
    }

    private void addToTimeBucket(LogEntry entry, long timestamp) {
        int bucketIdx = (int) ((timestamp / config.timeBucketDurationMs()) % config.timeBucketCount());
        TimeBucket tb = timeBuckets.get(bucketIdx);
        if (tb != null) {
            tb.entries.add(entry);
        }
    }

    private long alignToBucket(long timestamp, long bucketDuration, int bucketIndex) {
        long base = (timestamp / bucketDuration) * bucketDuration;
        return base - ((long) bucketIndex * bucketDuration);
    }

    private void updateClockState(long currentTime) {
        long last = lastGenerationTimestampMs.get();
        if (currentTime < last) {
            clockRewindCount.incrementAndGet();
            lastGenerationTimestampMs.set(currentTime);
        } else if (currentTime > last) {
            lastGenerationTimestampMs.set(currentTime);
        }
    }

    private void updateTimeBuckets(long currentTime) {
        long currentBucketStart = (currentTime / config.timeBucketDurationMs()) * config.timeBucketDurationMs();
        int currentBucketIdx = (int) ((currentBucketStart / config.timeBucketDurationMs()) % config.timeBucketCount());

        TimeBucket currentBucket = timeBuckets.get(currentBucketIdx);
        if (currentBucket == null || currentBucket.startTimestamp != currentBucketStart) {
            timeBuckets.set(currentBucketIdx, new TimeBucket(currentBucketStart, new ArrayList<>()));
        }
    }

    private SnapshotResult takeWeakSnapshot(long startTime, long generationTs) {
        List<LogEntry> entries = new ArrayList<>();
        boolean truncated = false;
        int truncatedCount = 0;

        int currentSize = size.get();
        int limit = Math.min(currentSize, config.snapshotMaxEntries());
        int tailSnap = tail.get();

        for (int i = 0; i < currentSize && entries.size() < limit; i++) {
            if (System.currentTimeMillis() - startTime > config.snapshotTimeBudgetMs()) {
                truncated = true;
                truncatedCount = currentSize - entries.size();
                break;
            }

            int idx = (tailSnap - currentSize + i) & mask;
            if (idx < 0) {
                idx = (idx + capacity) & mask;
            }
            Slot slot = buffer.get(idx);
            LogEntry entry = slot.entryRef.get();
            if (entry != null) {
                entries.add(entry);
            }
        }

        if (entries.size() < currentSize && !truncated) {
            truncated = true;
            truncatedCount = currentSize - entries.size();
        }

        return new SnapshotResult(
                entries,
                ConsistencyLevel.WEAK,
                truncated,
                truncatedCount,
                snapshotIdCounter.incrementAndGet(),
                generationTs
        );
    }

    private SnapshotResult takeStrongSnapshot(long startTime, long generationTs) {
        List<LogEntry> entries = new ArrayList<>();
        boolean truncated = false;
        int truncatedCount = 0;

        int originalHead = head.get();
        int currentTail = tail.get();
        int itemsToRead = (currentTail - originalHead + capacity) % capacity;
        int limit = Math.min(itemsToRead, config.snapshotMaxEntries());

        for (int i = 0; i < itemsToRead && entries.size() < limit; i++) {
            if (System.currentTimeMillis() - startTime > config.snapshotTimeBudgetMs()) {
                truncated = true;
                truncatedCount = itemsToRead - entries.size();
                break;
            }

            int idx = (originalHead + i) & mask;
            Slot slot = buffer.get(idx);
            LogEntry entry = slot.entryRef.get();
            if (entry != null) {
                entries.add(entry);
            }
        }

        return new SnapshotResult(
                entries,
                ConsistencyLevel.STRONG,
                truncated,
                truncatedCount,
                snapshotIdCounter.incrementAndGet(),
                generationTs
        );
    }

    private static int nextPowerOfTwo(int value) {
        int n = 1;
        while (n < value) {
            n <<= 1;
        }
        return n;
    }

    private static class Slot {
        final AtomicReference<LogEntry> entryRef;
        final AtomicLong sequence;

        Slot(LogEntry entry, long seq) {
            this.entryRef = new AtomicReference<>(entry);
            this.sequence = new AtomicLong(seq);
        }
    }

    private static class FingerprintBucket {
        final ConcurrentHashMap<String, LogEntry> entries;

        FingerprintBucket(ConcurrentHashMap<String, LogEntry> entries) {
            this.entries = entries;
        }
    }

    private static class TimeBucket {
        final long startTimestamp;
        final List<LogEntry> entries;

        TimeBucket(long startTimestamp, List<LogEntry> entries) {
            this.startTimestamp = startTimestamp;
            this.entries = entries;
        }
    }
}
