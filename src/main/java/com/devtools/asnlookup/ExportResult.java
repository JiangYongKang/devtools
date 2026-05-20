package com.devtools.asnlookup;

import java.util.List;

public record ExportResult(
        List<AsnEntry> entries,
        boolean isTruncated,
        int totalMatchingCount,
        String snapshotVersion,
        String sortKey
) {
}
