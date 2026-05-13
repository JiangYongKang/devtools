package com.devtools.cfghot;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;

public record CfgHotSnapshot(
        String registrationId,
        String filePath,
        long version,
        byte[] contentBytes,
        Map<String, Object> parsedContent,
        Instant createdAt,
        boolean valid
) {

    public CfgHotSnapshot {
        Objects.requireNonNull(registrationId, "registrationId must not be null");
        Objects.requireNonNull(filePath, "filePath must not be null");
        if (contentBytes == null) {
            contentBytes = new byte[0];
        } else {
            contentBytes = Arrays.copyOf(contentBytes, contentBytes.length);
        }
        if (parsedContent == null) {
            parsedContent = Collections.emptyMap();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public byte[] contentBytes() {
        return Arrays.copyOf(contentBytes, contentBytes.length);
    }

    public String contentAsString() {
        return new String(contentBytes, StandardCharsets.UTF_8);
    }

    public Map<String, Object> parsedContent() {
        return Collections.unmodifiableMap(parsedContent);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CfgHotSnapshot that = (CfgHotSnapshot) o;
        return version == that.version &&
                valid == that.valid &&
                Objects.equals(registrationId, that.registrationId) &&
                Objects.equals(filePath, that.filePath) &&
                Arrays.equals(contentBytes, that.contentBytes) &&
                Objects.equals(parsedContent, that.parsedContent);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(registrationId, filePath, version, parsedContent, createdAt, valid);
        result = 31 * result + Arrays.hashCode(contentBytes);
        return result;
    }
}
