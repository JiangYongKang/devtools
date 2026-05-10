package com.devtools.digest;

import java.util.List;

public record BatchHashDigestRequest(
        List<HashDigestRequest> items,
        boolean failFast
) {

    public BatchHashDigestRequest(List<HashDigestRequest> items) {
        this(items, false);
    }
}
