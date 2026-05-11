package com.devtools.strmetrics;

import java.util.List;

public record StringMetricsBatchRequest(
        List<StringMetricsRequest> items,
        Integer maxTotalBytes,
        boolean failFast
) {

    public int maxTotalBytesOrDefault() {
        return maxTotalBytes != null ? maxTotalBytes : 100_000_000;
    }
}
