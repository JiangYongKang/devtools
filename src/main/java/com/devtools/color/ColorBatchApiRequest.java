package com.devtools.color;

import java.util.List;

public record ColorBatchApiRequest(
        List<ColorConvertApiRequest> items,
        Boolean failFast
) {

    public ColorBatchRequest toServiceRequest() {
        if (items == null) {
            return null;
        }
        List<ColorConvertRequest> serviceItems = items.stream()
                .map(ColorConvertApiRequest::toServiceRequest)
                .toList();
        return new ColorBatchRequest(serviceItems, failFast);
    }
}
