package com.devtools.gracefuldrain;

public enum DrainPhase {
    PREPARE(0, 5000),
    STOP_NEW_TASKS(1, 3000),
    WAIT_IN_FLIGHT(2, 30000),
    FORCE_CANCEL(3, 10000),
    FINALIZE(4, 5000);

    private final int order;
    private final long defaultTimeoutMs;

    DrainPhase(int order, long defaultTimeoutMs) {
        this.order = order;
        this.defaultTimeoutMs = defaultTimeoutMs;
    }

    public int getOrder() {
        return order;
    }

    public long getDefaultTimeoutMs() {
        return defaultTimeoutMs;
    }

    public static DrainPhase fromOrder(int order) {
        for (DrainPhase phase : values()) {
            if (phase.order == order) {
                return phase;
            }
        }
        return null;
    }
}
