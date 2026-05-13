package com.devtools.cfghot.api;

import com.devtools.cfghot.CfgHotSnapshot;

import java.time.Instant;
import java.util.Map;

public record CfgHotSnapshotView(
        String registrationId,
        String filePath,
        long version,
        String content,
        Map<String, Object> parsedContent,
        Instant createdAt,
        boolean valid
) {
    public static CfgHotSnapshotView fromSnapshot(CfgHotSnapshot snapshot) {
        return new CfgHotSnapshotView(
                snapshot.registrationId(),
                snapshot.filePath(),
                snapshot.version(),
                snapshot.contentAsString(),
                snapshot.parsedContent(),
                snapshot.createdAt(),
                snapshot.valid()
        );
    }
}
