package com.devtools.cfghot;

import java.time.Instant;
import java.util.Objects;

public class CfgHotEvent {

    public enum EventType {
        LOADED,
        UPDATED,
        VALIDATION_FAILED,
        QUEUE_OVERFLOW,
        FILE_TOO_LARGE
    }

    private final EventType type;
    private final String registrationId;
    private final String filePath;
    private final CfgHotSnapshot currentSnapshot;
    private final CfgHotSnapshot previousSnapshot;
    private final String errorCode;
    private final String errorMessage;
    private final Instant timestamp;
    private final long eventSequence;

    public CfgHotEvent(EventType type, String registrationId, String filePath,
                       CfgHotSnapshot currentSnapshot, CfgHotSnapshot previousSnapshot,
                       String errorCode, String errorMessage, long eventSequence) {
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.registrationId = Objects.requireNonNull(registrationId, "registrationId must not be null");
        this.filePath = Objects.requireNonNull(filePath, "filePath must not be null");
        this.currentSnapshot = currentSnapshot;
        this.previousSnapshot = previousSnapshot;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.timestamp = Instant.now();
        this.eventSequence = eventSequence;
    }

    public static CfgHotEvent loaded(String registrationId, String filePath,
                                     CfgHotSnapshot snapshot, long sequence) {
        return new CfgHotEvent(EventType.LOADED, registrationId, filePath,
                snapshot, null, null, null, sequence);
    }

    public static CfgHotEvent updated(String registrationId, String filePath,
                                      CfgHotSnapshot current, CfgHotSnapshot previous, long sequence) {
        return new CfgHotEvent(EventType.UPDATED, registrationId, filePath,
                current, previous, null, null, sequence);
    }

    public static CfgHotEvent validationFailed(String registrationId, String filePath,
                                               CfgHotSnapshot currentSnapshot,
                                               String errorCode, String errorMessage, long sequence) {
        return new CfgHotEvent(EventType.VALIDATION_FAILED, registrationId, filePath,
                currentSnapshot, currentSnapshot, errorCode, errorMessage, sequence);
    }

    public static CfgHotEvent queueOverflow(String registrationId, String filePath, long sequence) {
        return new CfgHotEvent(EventType.QUEUE_OVERFLOW, registrationId, filePath,
                null, null, "QUEUE_OVERFLOW",
                "Event queue overflow for registration: " + registrationId, sequence);
    }

    public static CfgHotEvent fileTooLarge(String registrationId, String filePath,
                                           int fileSize, int maxSize, long sequence) {
        return new CfgHotEvent(EventType.FILE_TOO_LARGE, registrationId, filePath,
                null, null, "FILE_TOO_LARGE",
                String.format("File size %d exceeds max %d", fileSize, maxSize), sequence);
    }

    public EventType type() { return type; }
    public String registrationId() { return registrationId; }
    public String filePath() { return filePath; }
    public CfgHotSnapshot currentSnapshot() { return currentSnapshot; }
    public CfgHotSnapshot previousSnapshot() { return previousSnapshot; }
    public String errorCode() { return errorCode; }
    public String errorMessage() { return errorMessage; }
    public Instant timestamp() { return timestamp; }
    public long eventSequence() { return eventSequence; }
}
