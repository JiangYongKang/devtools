package com.devtools.flakeid;

public final class FlakeIdConfig {

    public static final long EPOCH = 1704067200000L;

    public static final int TIMESTAMP_BITS = 41;
    public static final int WORKER_ID_BITS = 10;
    public static final int SEQUENCE_BITS = 12;

    public static final int WORKER_ID_SHIFT = SEQUENCE_BITS;
    public static final int TIMESTAMP_SHIFT = WORKER_ID_BITS + SEQUENCE_BITS;

    public static final long MAX_WORKER_ID = (1L << WORKER_ID_BITS) - 1;
    public static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;

    public static final int MAX_BATCH_SIZE = 1024;

    public static final int DECIMAL_STRING_MIN_LENGTH = 15;
    public static final int DECIMAL_STRING_MAX_LENGTH = 19;

    public static final int CLOCK_BACKOFF_TOLERANCE_MS = 100;
    public static final int MAX_SPIN_ATTEMPTS = 1000;

    private FlakeIdConfig() {
    }
}
