package com.devtools.batchshard;

import java.util.List;

public record BatchShardElement<T>(
        String shardKey,
        T payload
) {
    public static <T> BatchShardElement<T> of(String shardKey, T payload) {
        return new BatchShardElement<>(shardKey, payload);
    }
}
