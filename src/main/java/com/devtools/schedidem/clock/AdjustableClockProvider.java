package com.devtools.schedidem.clock;

import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

public class AdjustableClockProvider implements ClockProvider {

    private final AtomicReference<Instant> currentInstant;
    private final ZoneId zone;

    public AdjustableClockProvider(Instant initialInstant, ZoneId zone) {
        this.currentInstant = new AtomicReference<>(initialInstant);
        this.zone = zone;
    }

    public static AdjustableClockProvider of(Instant initialInstant, ZoneId zone) {
        return new AdjustableClockProvider(initialInstant, zone);
    }

    @Override
    public Instant now() {
        return currentInstant.get();
    }

    @Override
    public ZoneId zone() {
        return zone;
    }

    public void setInstant(Instant instant) {
        currentInstant.set(instant);
    }

    public void advanceSeconds(long seconds) {
        currentInstant.updateAndGet(instant -> instant.plusSeconds(seconds));
    }

    public void advanceMillis(long millis) {
        currentInstant.updateAndGet(instant -> instant.plusMillis(millis));
    }
}
