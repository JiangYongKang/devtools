package com.devtools.flakeid;

public record FlakeIdParts(
        long timestamp,
        long workerId,
        long sequence
) {
}
