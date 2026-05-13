package com.devtools.batchshard;

import java.util.List;

public interface ShardWorker<T> {
    void process(List<BatchShardElement<T>> elements, ShardProgressCallback progressCallback) throws Exception;
}
