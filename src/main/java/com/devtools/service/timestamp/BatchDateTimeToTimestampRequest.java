package com.devtools.service.timestamp;

import java.util.List;

public record BatchDateTimeToTimestampRequest(
        List<DateTimeToTimestampRequest> items,
        boolean failFast
) {}
