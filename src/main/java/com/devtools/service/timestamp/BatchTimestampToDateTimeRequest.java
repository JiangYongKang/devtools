package com.devtools.service.timestamp;

import java.util.List;

public record BatchTimestampToDateTimeRequest(
        List<TimestampToDateTimeRequest> items,
        boolean failFast
) {}
