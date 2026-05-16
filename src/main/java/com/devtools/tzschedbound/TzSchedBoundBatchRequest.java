package com.devtools.tzschedbound;

import java.util.List;

public record TzSchedBoundBatchRequest(
        List<TzSchedBoundRequest> items,
        Boolean failFast
) {

    public boolean isFailFast() {
        return Boolean.TRUE.equals(failFast);
    }
}
