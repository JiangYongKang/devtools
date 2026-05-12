package com.devtools.flakeid;

public record FlakeIdParseResult(
        String originalId,
        long timestamp,
        String timestampIso,
        long workerId,
        long sequence,
        long timeSinceEpoch,
        String epoch,
        int timestampBits,
        int workerIdBits,
        int sequenceBits
) {
}
