package com.devtools.schedidem.clock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

public interface ClockProvider {

    Instant now();

    ZoneId zone();

    static ClockProvider systemDefault() {
        return new ClockProvider() {
            private final Clock clock = Clock.systemDefaultZone();

            @Override
            public Instant now() {
                return Instant.now(clock);
            }

            @Override
            public ZoneId zone() {
                return clock.getZone();
            }
        };
    }
}
