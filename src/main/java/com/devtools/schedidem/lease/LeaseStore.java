package com.devtools.schedidem.lease;

import java.time.Instant;
import java.util.Optional;

public interface LeaseStore {

    Optional<LeaseEntry> tryAcquire(String logicalKey, Instant now, long ttlSeconds, String instanceId);

    Optional<LeaseEntry> query(String logicalKey, Instant now);

    Optional<LeaseEntry> getCurrent(String logicalKey);

    record LeaseEntry(
            String logicalKey,
            String instanceId,
            Instant acquiredAt,
            Instant expiresAt,
            Instant targetFireTime,
            String idemSalt,
            String expressionVersion
    ) {
    }
}
