package com.devtools.validchain;

import java.util.List;
import java.util.Map;

public record ValidateApiRequest(
        String snapshotId,
        String version,
        String locale,
        Map<String, Object> fieldValues,
        List<Map<String, Object>> batchFieldValues
) {
}
