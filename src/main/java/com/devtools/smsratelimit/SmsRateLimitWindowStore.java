package com.devtools.smsratelimit;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public class SmsRateLimitWindowStore {

    private final ConcurrentHashMap<String, WindowState> windows = new ConcurrentHashMap<>();
    private final SmsRateLimitClock clock;

    public SmsRateLimitWindowStore(SmsRateLimitClock clock) {
        this.clock = clock;
    }

    public WindowDecision checkAndIncrement(String key, long windowSizeSeconds, long limit, 
                                             long burstLimit, long maxClockSkewMillis) {
        long currentTime = clock.millis();
        long windowSizeMillis = windowSizeSeconds * 1000L;

        WindowState state = windows.compute(key, (k, existing) -> {
            if (existing == null) {
                return new WindowState(currentTime, new AtomicLong(1), new AtomicLong(1));
            }

            long timeDiff = currentTime - existing.windowStart.get();

            if (timeDiff < -maxClockSkewMillis) {
                return new WindowState(currentTime, new AtomicLong(1), new AtomicLong(1));
            }

            if (timeDiff >= windowSizeMillis) {
                return new WindowState(currentTime, new AtomicLong(1), new AtomicLong(1));
            }

            long elapsedRatio = timeDiff * 100 / windowSizeMillis;
            long decayAmount = (existing.totalCount.get() * elapsedRatio) / 100;
            long newTotalCount = Math.max(0, existing.totalCount.get() - decayAmount) + 1;
            long newBurstCount = existing.burstCount.incrementAndGet();

            return new WindowState(existing.windowStart.get(), 
                                   new AtomicLong(newTotalCount), 
                                   new AtomicLong(newBurstCount));
        });

        long effectiveCount = state.totalCount.get();
        long effectiveBurst = state.burstCount.get();

        boolean windowLimitExceeded = effectiveCount > limit;
        boolean burstLimitExceeded = effectiveBurst > burstLimit;

        long remainingSeconds = 0;
        if (windowLimitExceeded) {
            long timeInWindow = currentTime - state.windowStart.get();
            remainingSeconds = Math.max(0, (windowSizeMillis - timeInWindow + 999) / 1000);
        }

        String snapshotHash = generateSnapshotHash(key, windowSizeSeconds, limit, 
                                                    burstLimit, effectiveCount, 
                                                    effectiveBurst, state.windowStart.get());

        return new WindowDecision(windowLimitExceeded, burstLimitExceeded, 
                                  effectiveCount, effectiveBurst, 
                                  remainingSeconds, snapshotHash);
    }

    public void decrementBurst(String key) {
        WindowState state = windows.get(key);
        if (state != null) {
            long current = state.burstCount.get();
            if (current > 0) {
                state.burstCount.decrementAndGet();
            }
        }
    }

    public void resetWindow(String key) {
        windows.remove(key);
    }

    public int getWindowCount() {
        return windows.size();
    }

    private String generateSnapshotHash(String key, long windowSize, long limit, 
                                         long burstLimit, long count, long burst, 
                                         long windowStart) {
        String raw = key + "|" + windowSize + "|" + limit + "|" + burstLimit + "|" + 
                     count + "|" + burst + "|" + windowStart;
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] hash = md.digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString().substring(0, 12);
        } catch (java.security.NoSuchAlgorithmException e) {
            return Integer.toHexString(raw.hashCode());
        }
    }

    public static class WindowState {
        final AtomicReference<Long> windowStart;
        final AtomicLong totalCount;
        final AtomicLong burstCount;

        WindowState(long windowStart, AtomicLong totalCount, AtomicLong burstCount) {
            this.windowStart = new AtomicReference<>(windowStart);
            this.totalCount = totalCount;
            this.burstCount = burstCount;
        }
    }

    public record WindowDecision(
        boolean windowLimitExceeded,
        boolean burstLimitExceeded,
        long effectiveCount,
        long effectiveBurst,
        long coolDownRemainingSeconds,
        String snapshotHash
    ) {
    }
}
