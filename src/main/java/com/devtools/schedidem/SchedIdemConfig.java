package com.devtools.schedidem;

public final class SchedIdemConfig {

    private SchedIdemConfig() {
    }

    public static final int MAX_TRIGGER_KEY_LENGTH = 256;
    public static final int MAX_IDEM_SALT_LENGTH = 128;
    public static final int MAX_SCHEDULE_EXPRESSION_LENGTH = 256;
    public static final int MAX_HISTORY_RECORDS = 100;
    public static final int MIN_WINDOW_SECONDS = 1;
    public static final int MAX_WINDOW_SECONDS = 86400;
    public static final int MIN_MISS_TOLERANCE_SECONDS = 0;
    public static final int MAX_MISS_TOLERANCE_SECONDS = 86400;
    public static final int DEFAULT_WINDOW_SECONDS = 60;
    public static final int DEFAULT_MISS_TOLERANCE_SECONDS = 0;
    public static final int MAX_ITERATIONS = 10000;
}
