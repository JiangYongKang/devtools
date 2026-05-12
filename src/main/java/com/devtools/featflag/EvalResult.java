package com.devtools.featflag;

import java.util.List;

public record EvalResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int errorCount,
        List<EvalResultItem> items
) {
}
