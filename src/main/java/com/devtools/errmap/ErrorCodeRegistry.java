package com.devtools.errmap;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

public class ErrorCodeRegistry {

    public static final int MAX_MAPPING_COUNT = 1024;
    public static final int MAX_DIAGNOSTIC_LENGTH = 2048;
    public static final int MAX_DIAGNOSTIC_DEPTH = 3;
    public static final String TRUNCATED_SUFFIX = "...[TRUNCATED]";

    private final AtomicReference<RegistrySnapshot> snapshotRef = new AtomicReference<>();

    public ErrorCodeRegistry() {
        this.snapshotRef.set(new RegistrySnapshot("default", Map.of(), Map.of()));
    }

    public void loadSnapshot(String version, Map<String, MappingEntry> mappings, Map<String, String> externalToInternal) {
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("version cannot be blank");
        }
        if (mappings == null) {
            throw new IllegalArgumentException("mappings cannot be null");
        }
        if (mappings.size() > MAX_MAPPING_COUNT) {
            throw new IllegalArgumentException("mappings count exceeds limit: " + MAX_MAPPING_COUNT);
        }
        Map<String, MappingEntry> immutableMappings = Collections.unmodifiableMap(new ConcurrentHashMap<>(mappings));
        Map<String, String> immutableReverse = externalToInternal == null ? Map.of() 
                : Collections.unmodifiableMap(new ConcurrentHashMap<>(externalToInternal));
        this.snapshotRef.set(new RegistrySnapshot(version, immutableMappings, immutableReverse));
    }

    public RegistrySnapshot getSnapshot() {
        return snapshotRef.get();
    }

    public static class RegistrySnapshot {
        private final String version;
        private final Map<String, MappingEntry> mappings;
        private final Map<String, String> externalToInternal;

        RegistrySnapshot(String version, Map<String, MappingEntry> mappings, Map<String, String> externalToInternal) {
            this.version = version;
            this.mappings = mappings;
            this.externalToInternal = externalToInternal;
        }

        public String getVersion() {
            return version;
        }

        public MappingEntry getMapping(String internalCode) {
            return mappings.get(internalCode);
        }

        public Map<String, MappingEntry> getMappings() {
            return mappings;
        }

        public String getInternalByExternal(String externalCode) {
            return externalToInternal.get(externalCode);
        }
    }

    public static class MappingEntry {
        private final String externalCode;
        private final int httpStatus;
        private final boolean retryable;
        private final boolean idempotent;
        private final String userMessage;
        private final String deprecationInfo;

        public MappingEntry(String externalCode, int httpStatus, boolean retryable, 
                           boolean idempotent, String userMessage) {
            this(externalCode, httpStatus, retryable, idempotent, userMessage, null);
        }

        public MappingEntry(String externalCode, int httpStatus, boolean retryable, 
                           boolean idempotent, String userMessage, String deprecationInfo) {
            this.externalCode = externalCode;
            this.httpStatus = httpStatus;
            this.retryable = retryable;
            this.idempotent = idempotent;
            this.userMessage = userMessage;
            this.deprecationInfo = deprecationInfo;
        }

        public String getExternalCode() { return externalCode; }
        public int getHttpStatus() { return httpStatus; }
        public boolean isRetryable() { return retryable; }
        public boolean isIdempotent() { return idempotent; }
        public String getUserMessage() { return userMessage; }
        public String getDeprecationInfo() { return deprecationInfo; }
        public boolean isDeprecated() { return deprecationInfo != null; }
    }
}
