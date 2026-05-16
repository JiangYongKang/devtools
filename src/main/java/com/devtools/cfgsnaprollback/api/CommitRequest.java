package com.devtools.cfgsnaprollback.api;

import java.util.Map;

public record CommitRequest(
        Map<String, String> entries,
        String label,
        String expectedCurrentSnapshotId
) {}
