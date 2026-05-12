package com.devtools.ratelimit;

import java.util.List;

public record RateLimitBatchRequest(
        List<RateLimitRequest> requests
) {}
