package com.devtools.cfgsnaprollback.api;

import java.util.Map;

public record PrecommitRequest(
        Map<String, String> entries,
        String label
) {}
