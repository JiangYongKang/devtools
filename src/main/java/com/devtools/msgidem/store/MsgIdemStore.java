package com.devtools.msgidem.store;

import com.devtools.msgidem.MsgIdemState;
import com.devtools.msgidem.DeadLetterReason;

import java.time.Instant;
import java.util.Optional;

public interface MsgIdemStore {

    StoreEntry getEntry(String compositeKey);

    StoreEntry createOrGetEntry(String compositeKey, Instant now);

    StoreEntry updateStatus(String compositeKey, MsgIdemState newState, Instant now);

    StoreEntry incrementRetry(String compositeKey, Instant now);

    StoreEntry markDeadLetter(
            String compositeKey,
            DeadLetterReason reason,
            String errorMessage,
            Instant now
    );

    Optional<StoreEntry> query(String compositeKey);

    void cleanupExpired(Instant cutoffTime);

    enum StoreResult {
        CREATED,
        EXISTING,
        WINDOW_FULL,
        STORE_FAILURE
    }

    record StoreEntry(
            String compositeKey,
            MsgIdemState state,
            Instant firstSeenAt,
            Instant lastAttemptAt,
            int retryCount,
            DeadLetterReason deadLetterReason,
            String lastErrorMessage
    ) {
    }
}
