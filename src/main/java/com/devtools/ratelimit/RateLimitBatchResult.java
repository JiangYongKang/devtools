package com.devtools.ratelimit;

import java.util.List;

public record RateLimitBatchResult(
        List<RateLimitResult> results
) {}
