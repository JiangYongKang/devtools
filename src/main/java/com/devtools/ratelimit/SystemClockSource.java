package com.devtools.ratelimit;

public class SystemClockSource implements ClockSource {
    @Override
    public long millis() {
        return System.currentTimeMillis();
    }
}
