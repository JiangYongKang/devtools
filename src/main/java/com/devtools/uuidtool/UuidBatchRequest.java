package com.devtools.uuidtool;

import java.util.List;

public record UuidBatchRequest(
        List<String> items,
        boolean failFast
) {

    public static UuidBatchRequest of(List<String> items) {
        return new UuidBatchRequest(items, false);
    }

    public static UuidBatchRequest of(List<String> items, boolean failFast) {
        return new UuidBatchRequest(items, failFast);
    }
}
