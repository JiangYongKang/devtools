package com.devtools.flakeid;

import java.util.List;

public record FlakeIdGenerateResult(
        List<String> ids,
        long workerId,
        int count,
        String epoch,
        int timestampBits,
        int workerIdBits,
        int sequenceBits,
        long maxSequencePerMs
) {
}
