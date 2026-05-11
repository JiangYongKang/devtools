package com.devtools.unicodequery;

import java.util.List;

public record UnicodeBatchApiRequest(
        List<UnicodeApiRequest> items,
        Boolean failFast
) {
}
