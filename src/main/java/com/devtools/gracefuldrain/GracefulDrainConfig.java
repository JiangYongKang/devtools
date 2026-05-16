package com.devtools.gracefuldrain;

public final class GracefulDrainConfig {
    public static final int MAX_IN_FLIGHT_TASKS = 1000;
    public static final int MAX_TASK_KEY_LENGTH = 256;
    public static final long POLL_INTERVAL_MS = 500;
    public static final long MAX_GLOBAL_DEADLINE_MS = 300000;
    public static final String PHASE_ORDER_VERSION = "1.0";
    public static final int MAX_PHASE_COUNT = 10;

    private GracefulDrainConfig() {
    }
}
