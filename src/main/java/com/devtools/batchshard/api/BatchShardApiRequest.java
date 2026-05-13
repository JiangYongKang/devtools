package com.devtools.batchshard.api;

import java.util.List;

public record BatchShardApiRequest(
        Integer parallelism,
        Integer shardCount,
        List<BatchShardApiItem> items
) {
    public record BatchShardApiItem(
            String shardKey,
            Object payload
    ) {
    }
}
