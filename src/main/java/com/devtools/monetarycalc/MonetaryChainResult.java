package com.devtools.monetarycalc;

import java.math.BigDecimal;
import java.util.List;

public record MonetaryChainResult(
        MonetaryAmount finalAmount,
        List<StepResult> stepResults,
        BigDecimal cumulativeErrorBound,
        BigDecimal actualCumulativeError,
        int totalSteps
) {
}
