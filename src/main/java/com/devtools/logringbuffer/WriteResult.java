package com.devtools.logringbuffer;

public record WriteResult(
        boolean accepted,
        boolean dropped,
        boolean merged,
        boolean timedOut,
        long acceptedCount,
        long droppedCount,
        long mergedCount,
        long overwrittenCount
) {
    public static final WriteResult ACCEPTED = new WriteResult(
            true, false, false, false, 1, 0, 0, 0
    );

    public static final WriteResult DROPPED = new WriteResult(
            false, true, false, false, 0, 1, 0, 0
    );

    public static final WriteResult TIMED_OUT = new WriteResult(
            false, false, false, true, 0, 0, 0, 0
    );

    public static WriteResult merged(long mergedCount) {
        return new WriteResult(false, false, true, false, 0, 0, mergedCount, 0);
    }

    public static WriteResult overwritten(long overwrittenCount) {
        return new WriteResult(true, false, false, false, 1, 0, 0, overwrittenCount);
    }
}
