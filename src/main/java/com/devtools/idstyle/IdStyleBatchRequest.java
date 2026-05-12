package com.devtools.idstyle;

import java.util.List;

public record IdStyleBatchRequest(
        List<IdStyleConvertRequest> items,
        Boolean failFast
) {
}
