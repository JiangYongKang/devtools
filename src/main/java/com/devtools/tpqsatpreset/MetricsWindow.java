package com.devtools.tpqsatpreset;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public class MetricsWindow {
    private static final long WINDOW_RESET_MS = 60_000L;
    private static final long MAX_REJECTION_COUNT = 1_000_000_000L;

    private final AtomicLong rejectionCount = new AtomicLong(0);
    private final AtomicLong submissionCount = new AtomicLong(0);
    private final AtomicReference<Long> windowStartMs = new AtomicReference<>(System.currentTimeMillis());

    public long getRejectionCount() {
        checkAndResetWindow();
        return rejectionCount.get();
    }

    public long getSubmissionCount() {
        checkAndResetWindow();
        return submissionCount.get();
    }

    public void incrementRejection() {
        checkAndResetWindow();
        long current = rejectionCount.incrementAndGet();
        if (current >= MAX_REJECTION_COUNT) {
            rejectionCount.set(0);
        }
    }

    public void incrementSubmission() {
        checkAndResetWindow();
        submissionCount.incrementAndGet();
    }

    public double getRejectionRate() {
        checkAndResetWindow();
        long submissions = submissionCount.get();
        if (submissions == 0) {
            return 0.0;
        }
        return (double) rejectionCount.get() / submissions;
    }

    public long getWindowResetMs() {
        return WINDOW_RESET_MS;
    }

    private void checkAndResetWindow() {
        long now = System.currentTimeMillis();
        Long start = windowStartMs.get();
        if (now - start >= WINDOW_RESET_MS) {
            if (windowStartMs.compareAndSet(start, now)) {
                rejectionCount.set(0);
                submissionCount.set(0);
            }
        }
    }

    public void reset() {
        windowStartMs.set(System.currentTimeMillis());
        rejectionCount.set(0);
        submissionCount.set(0);
    }
}
