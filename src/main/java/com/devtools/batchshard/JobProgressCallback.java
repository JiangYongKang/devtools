package com.devtools.batchshard;

import java.util.function.Consumer;

public interface JobProgressCallback {
    void onProgress(JobProgress progress);
}
