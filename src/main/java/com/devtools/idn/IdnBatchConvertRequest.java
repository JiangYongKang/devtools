package com.devtools.idn;

import java.util.List;

public record IdnBatchConvertRequest(
        List<IdnConvertRequest> items,
        String direction,
        Boolean lowerCaseOutput,
        Boolean allowMixedScript,
        Integer maxLabelLength,
        Integer maxTotalLength,
        Integer maxLabelCount,
        Integer maxBatchSize,
        Boolean failFast
) {

    public IdnBatchConvertRequest(List<IdnConvertRequest> items) {
        this(items, null, null, null, null, null, null, null, null);
    }

    public String effectiveDirection() {
        return direction != null ? direction : IdnConvertRequest.DIRECTION_TO_PUNYCODE;
    }

    public boolean effectiveLowerCaseOutput() {
        return lowerCaseOutput != null ? lowerCaseOutput : true;
    }

    public boolean effectiveAllowMixedScript() {
        return allowMixedScript != null ? allowMixedScript : false;
    }

    public int effectiveMaxLabelLength() {
        return maxLabelLength != null ? maxLabelLength : IdnService.getDefaultMaxLabelLength();
    }

    public int effectiveMaxTotalLength() {
        return maxTotalLength != null ? maxTotalLength : IdnService.getDefaultMaxTotalLength();
    }

    public int effectiveMaxLabelCount() {
        return maxLabelCount != null ? maxLabelCount : IdnService.getDefaultMaxLabelCount();
    }

    public int effectiveMaxBatchSize() {
        return maxBatchSize != null ? maxBatchSize : IdnService.getDefaultMaxBatchSize();
    }

    public boolean effectiveFailFast() {
        return failFast != null ? failFast : false;
    }
}
