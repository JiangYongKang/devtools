package com.devtools.flakeid;

public record FlakeIdGenerateRequest(
        Long workerId,
        Integer count
) {
    public static FlakeIdGenerateRequest withDefaults() {
        return new FlakeIdGenerateRequest(null, null);
    }

    public static FlakeIdGenerateRequest withWorkerId(long workerId) {
        return new FlakeIdGenerateRequest(workerId, null);
    }

    public static FlakeIdGenerateRequest withBatch(long workerId, int count) {
        return new FlakeIdGenerateRequest(workerId, count);
    }
}
