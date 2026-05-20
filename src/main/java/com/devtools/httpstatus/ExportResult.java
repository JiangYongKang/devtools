package com.devtools.httpstatus;

import java.util.List;

public record ExportResult(
        List<StatusEntry> entries,
        boolean isTruncated,
        int totalCount,
        String version
) {
}
