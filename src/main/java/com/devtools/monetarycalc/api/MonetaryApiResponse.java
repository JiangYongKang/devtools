package com.devtools.monetarycalc.api;

import java.math.BigDecimal;
import java.util.List;

public record MonetaryApiResponse(
        String amount,
        String currencyCode,
        String formattedAmount,
        Integer resultScale,
        String roundingMode,
        BigDecimal cumulativeErrorBound,
        BigDecimal actualCumulativeError,
        Integer totalSteps,
        List<StepDetail> stepDetails,
        String currencyTableVersion
) {
    public record StepDetail(
            Integer stepIndex,
            String operationType,
            String intermediateValue,
            String roundedValue,
            String roundingError,
            String currencyCode
    ) {
    }
}
