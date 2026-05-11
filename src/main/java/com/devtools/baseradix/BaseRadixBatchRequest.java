package com.devtools.baseradix;

import java.util.List;

public record BaseRadixBatchRequest(
        List<BaseRadixConvertRequest> items,
        Boolean failFast
) {

    public BaseRadixBatchRequest(List<BaseRadixConvertRequest> items) {
        this(items, false);
    }
}
