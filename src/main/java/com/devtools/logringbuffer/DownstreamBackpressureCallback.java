package com.devtools.logringbuffer;

import java.util.List;

@FunctionalInterface
public interface DownstreamBackpressureCallback {
    boolean shouldApplyBackpressure(List<LogEntry> pendingEntries, int capacityInUse);
}
