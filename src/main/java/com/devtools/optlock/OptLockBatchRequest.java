package com.devtools.optlock;

import java.util.List;

public record OptLockBatchRequest(
        List<OptLockRequest> items
) {
}
