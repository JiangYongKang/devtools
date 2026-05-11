package com.devtools.ipv4net;

import java.util.List;

public record Ipv4NetBatchRequest(
        List<Ipv4NetRequest> items,
        Boolean failFast
) {
}
