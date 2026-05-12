package com.devtools.idemkey;

import java.time.Instant;

public record IdemKeyResult(
        String idemKey,
        IdemKeyState state,
        Instant firstSeenAt,
        Instant currentSeenAt,
        long windowRemainingSeconds
) {}
