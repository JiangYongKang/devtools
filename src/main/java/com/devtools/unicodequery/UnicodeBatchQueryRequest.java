package com.devtools.unicodequery;

import java.util.List;

public record UnicodeBatchQueryRequest(
        List<UnicodeQueryRequest> items,
        Boolean failFast
) {

    public boolean failFastOrDefault() {
        return failFast != null && failFast;
    }
}
