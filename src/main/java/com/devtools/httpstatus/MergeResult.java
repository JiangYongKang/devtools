package com.devtools.httpstatus;

import java.util.List;

public record MergeResult(
        boolean success,
        String newVersion,
        int addedCount,
        int updatedCount,
        int conflictCount,
        List<ConflictEntry> conflicts
) {
    public record ConflictEntry(
            int code,
            String existingReasonPhrase,
            String incomingReasonPhrase,
            String conflictType
    ) {
    }
}
