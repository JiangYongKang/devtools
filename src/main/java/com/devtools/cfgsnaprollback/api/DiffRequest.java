package com.devtools.cfgsnaprollback.api;

public record DiffRequest(
        String baseSnapshotId,
        String targetSnapshotId
) {}
