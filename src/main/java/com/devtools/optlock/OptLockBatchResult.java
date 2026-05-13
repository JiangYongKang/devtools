package com.devtools.optlock;

import java.util.List;

public record OptLockBatchResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int conflictCount,
        int errorCount,
        List<OptLockResult> items
) {
    public static OptLockBatchResult aggregate(List<OptLockResult> results) {
        int successCount = 0;
        int conflictCount = 0;
        int errorCount = 0;
        
        for (OptLockResult r : results) {
            if (r.success()) {
                successCount++;
            } else if ("VERSION_CONFLICT".equals(r.errorCode())) {
                conflictCount++;
            } else {
                errorCount++;
            }
        }
        
        return new OptLockBatchResult(
                successCount == results.size(),
                results.size(),
                successCount,
                conflictCount,
                errorCount,
                results
        );
    }
}
