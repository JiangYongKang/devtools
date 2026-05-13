package com.devtools.msgidem.store;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.devtools.msgidem.DeadLetterReason;
import com.devtools.msgidem.MsgIdemState;

public class InMemoryMsgIdemStore implements MsgIdemStore {

    private final Map<String, StoreEntry> entries = new ConcurrentHashMap<>();
    private final boolean simulateFailure;

    public InMemoryMsgIdemStore() {
        this(false);
    }

    public InMemoryMsgIdemStore(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    @Override
    public StoreEntry getEntry(String compositeKey) {
        return entries.get(compositeKey);
    }

    @Override
    public StoreEntry createOrGetEntry(String compositeKey, Instant now) {
        if (simulateFailure) {
            throw new RuntimeException("Simulated store failure");
        }

        StoreEntry existing = entries.get(compositeKey);
        if (existing != null) {
            return existing;
        }

        StoreEntry newEntry = new StoreEntry(
                compositeKey,
                MsgIdemState.PROCESSING,
                now,
                now,
                0,
                null,
                null
        );

        StoreEntry prev = entries.putIfAbsent(compositeKey, newEntry);
        return prev != null ? prev : newEntry;
    }

    @Override
    public StoreEntry updateStatus(String compositeKey, MsgIdemState newState, Instant now) {
        StoreEntry current = entries.get(compositeKey);
        if (current == null) {
            return null;
        }

        if (current.state() == MsgIdemState.DEAD_LETTER || current.state() == MsgIdemState.SUCCESS) {
            return current;
        }

        StoreEntry updated = new StoreEntry(
                current.compositeKey(),
                newState,
                current.firstSeenAt(),
                now,
                current.retryCount(),
                current.deadLetterReason(),
                current.lastErrorMessage()
        );

        entries.put(compositeKey, updated);
        return updated;
    }

    @Override
    public StoreEntry incrementRetry(String compositeKey, Instant now) {
        StoreEntry current = entries.get(compositeKey);
        if (current == null) {
            return null;
        }

        StoreEntry updated = new StoreEntry(
                current.compositeKey(),
                MsgIdemState.RETRYING,
                current.firstSeenAt(),
                now,
                current.retryCount() + 1,
                current.deadLetterReason(),
                current.lastErrorMessage()
        );

        entries.put(compositeKey, updated);
        return updated;
    }

    @Override
    public StoreEntry markDeadLetter(
            String compositeKey,
            DeadLetterReason reason,
            String errorMessage,
            Instant now
    ) {
        StoreEntry current = entries.get(compositeKey);
        if (current == null) {
            return null;
        }

        StoreEntry updated = new StoreEntry(
                current.compositeKey(),
                MsgIdemState.DEAD_LETTER,
                current.firstSeenAt(),
                now,
                current.retryCount(),
                reason,
                errorMessage
        );

        entries.put(compositeKey, updated);
        return updated;
    }

    @Override
    public Optional<StoreEntry> query(String compositeKey) {
        return Optional.ofNullable(entries.get(compositeKey));
    }

    @Override
    public void cleanupExpired(Instant cutoffTime) {
        entries.entrySet().removeIf(entry -> entry.getValue().lastAttemptAt().isBefore(cutoffTime));
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
    }
}
