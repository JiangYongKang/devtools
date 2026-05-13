package com.devtools.batchshard;

import java.util.List;

public interface ShardStrategy {
    <T> List<BatchShard<T>> partition(List<BatchShardElement<T>> elements, int targetShardCount, String salt);
}
