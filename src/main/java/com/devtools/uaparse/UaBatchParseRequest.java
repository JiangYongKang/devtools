package com.devtools.uaparse;

import java.util.List;

public record UaBatchParseRequest(
        List<String> userAgents,
        Boolean failFast
) {

    public boolean failFastOrDefault() {
        return failFast == null || Boolean.TRUE.equals(failFast);
    }
}
