package com.devtools.optlock;

import java.util.List;
import java.util.Map;

public record OptLockApiRequest(
        List<OptLockApiItem> items
) {
    public record OptLockApiItem(
            String entityKey,
            Object expectVersion,
            Object newVersion,
            Map<String, Object> entityPayload
    ) {
        public OptLockRequest toServiceRequest() {
            return new OptLockRequest(entityKey, expectVersion, newVersion, entityPayload);
        }
    }

    public OptLockBatchRequest toServiceRequest() {
        if (items == null) {
            return new OptLockBatchRequest(List.of());
        }
        List<OptLockRequest> list = items.stream()
                .map(OptLockApiItem::toServiceRequest)
                .toList();
        return new OptLockBatchRequest(list);
    }
}
