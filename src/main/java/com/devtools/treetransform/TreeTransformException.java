package com.devtools.treetransform;

import java.util.List;

public class TreeTransformException extends RuntimeException {
    private final String errorCode;
    private final List<ConflictInfo> conflicts;
    private final CycleWitness cycleWitness;

    public TreeTransformException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.conflicts = null;
        this.cycleWitness = null;
    }

    public TreeTransformException(String errorCode, String message, List<ConflictInfo> conflicts) {
        super(message);
        this.errorCode = errorCode;
        this.conflicts = conflicts;
        this.cycleWitness = null;
    }

    public TreeTransformException(String errorCode, String message, CycleWitness cycleWitness) {
        super(message);
        this.errorCode = errorCode;
        this.conflicts = null;
        this.cycleWitness = cycleWitness;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public List<ConflictInfo> getConflicts() {
        return conflicts;
    }

    public CycleWitness getCycleWitness() {
        return cycleWitness;
    }

    public record ConflictInfo(
            String path,
            String existingValue,
            String newValue,
            String reason
    ) {
    }

    public record CycleWitness(
            List<String> path,
            String message
    ) {
    }
}
