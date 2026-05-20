package com.devtools.asnlookup;

import java.util.List;

public record MergeResult(
        boolean success,
        String newVersion,
        int addedCount,
        int updatedCount,
        int skippedCount,
        int conflictCount,
        List<ConflictEntry> conflicts
) {
    public record ConflictEntry(
            long asn,
            String existingName,
            String incomingName,
            String conflictType,
            String conflictDetail
    ) {
    }
}
