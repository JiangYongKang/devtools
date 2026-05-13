package com.devtools.batchshard;

public interface ShardProgressCallback {
    void onProgress(int processedCount);
}
