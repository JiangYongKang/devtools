package com.devtools.mimehint;

import java.util.List;

public record MimeHintResult(
        String tableVersion,
        int totalKeys,
        int matchedCount,
        int unknownCount,
        List<KeyResult> results
) {

    public record KeyResult(
            String key,
            int index,
            boolean found,
            boolean isAmbiguous,
            List<String> values,
            String primaryValue,
            String unknownReason
    ) {
    }
}
