package com.devtools.batchshard;

import java.util.List;

public record BatchShard<T>(
        int shardIndex,
        String shardKeyRange,
        List<BatchShardElement<T>> elements
) {
    public int size() {
        return elements.size();
    }
}
