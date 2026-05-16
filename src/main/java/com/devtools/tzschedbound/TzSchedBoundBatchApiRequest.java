package com.devtools.tzschedbound;

import java.util.List;

public record TzSchedBoundBatchApiRequest(
        List<TzSchedBoundApiRequest> items,
        Boolean failFast
) {

    public TzSchedBoundBatchRequest toServiceRequest() {
        List<TzSchedBoundRequest> serviceItems = items != null
                ? items.stream().map(TzSchedBoundApiRequest::toServiceRequest).toList()
                : List.of();
        return new TzSchedBoundBatchRequest(serviceItems, failFast);
    }
}
