package com.devtools.color;

import java.util.List;

public record ColorBatchRequest(
        List<ColorConvertRequest> items,
        Boolean failFast
) {

    public static ColorBatchRequest of(List<ColorConvertRequest> items) {
        return new ColorBatchRequest(items, false);
    }

    public static ColorBatchRequest of(List<ColorConvertRequest> items, boolean failFast) {
        return new ColorBatchRequest(items, failFast);
    }

    public boolean isFailFast() {
        return failFast != null && failFast;
    }
}
