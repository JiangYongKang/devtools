package com.devtools.tlsfp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class FingerprintLibrary {
    private final Map<String, FingerprintEntry> entries = new ConcurrentHashMap<>();
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final AtomicLong versionStamp = new AtomicLong(0);

    public ImportResult importEntries(List<FingerprintEntry> newEntries) {
        lock.writeLock().lock();
        try {
            List<FingerprintEntry> successEntries = new ArrayList<>();
            List<FailedEntry> failedEntries = new ArrayList<>();

            for (int i = 0; i < newEntries.size(); i++) {
                FingerprintEntry entry = newEntries.get(i);
                try {
                    validateEntry(entry);
                    if (entries.size() >= TlsFingerprintPolicy.FINGERPRINT_LIB_MAX_ENTRIES) {
                        failedEntries.add(new FailedEntry(i, "指纹库已达上限"));
                        continue;
                    }
                    entries.put(entry.fingerprintKey(), entry);
                    successEntries.add(entry);
                } catch (Exception e) {
                    failedEntries.add(new FailedEntry(i, e.getMessage()));
                }
            }

            if (!successEntries.isEmpty()) {
                versionStamp.incrementAndGet();
            }

            return new ImportResult(
                versionStamp.get(),
                successEntries.size(),
                failedEntries.size(),
                successEntries,
                failedEntries,
                entries.size()
            );
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void validateEntry(FingerprintEntry entry) {
        if (entry == null || entry.fingerprintKey() == null || entry.fingerprintKey().isBlank()) {
            throw new IllegalArgumentException("指纹键不能为空");
        }
        if (!TlsFingerprintPolicy.isPolicyVersionMatch(entry.policyVersion())) {
            throw new IllegalArgumentException("策略版本不匹配，期望: " + TlsFingerprintPolicy.POLICY_VERSION);
        }
        if (entry.fingerprintKey().length() != TlsFingerprintPolicy.HASH_TRUNCATE_LENGTH) {
            throw new IllegalArgumentException("指纹键长度不正确");
        }
    }

    public LibrarySnapshot getSnapshot() {
        lock.readLock().lock();
        try {
            return new LibrarySnapshot(
                versionStamp.get(),
                entries.size(),
                Collections.unmodifiableMap(new ConcurrentHashMap<>(entries))
            );
        } finally {
            lock.readLock().unlock();
        }
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public void clear() {
        lock.writeLock().lock();
        try {
            entries.clear();
            versionStamp.incrementAndGet();
        } finally {
            lock.writeLock().unlock();
        }
    }

    public record FingerprintEntry(
        String fingerprintKey,
        String policyVersion,
        String description,
        String category,
        long createdAt
    ) {}

    public record ImportResult(
        long versionStamp,
        int successCount,
        int failedCount,
        List<FingerprintEntry> successEntries,
        List<FailedEntry> failedEntries,
        int totalEntries
    ) {}

    public record FailedEntry(
        int index,
        String errorMessage
    ) {}

    public record LibrarySnapshot(
        long versionStamp,
        int entryCount,
        Map<String, FingerprintEntry> entries
    ) {}
}
