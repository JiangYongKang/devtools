package com.devtools.cidrparse;

import java.util.List;

public record CidrBatchParseRequest(
        List<CidrParseRequest> items,
        Boolean failFast
) {
    public CidrBatchParseRequest(List<CidrParseRequest> items) {
        this(items, false);
    }
}
