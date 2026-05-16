package com.devtools.monetarycalc;

import java.math.BigDecimal;

public record StepResult(
        int stepIndex,
        MonetaryOperation.OperationType operationType,
        BigDecimal intermediateValue,
        BigDecimal roundedValue,
        BigDecimal roundingError,
        String currencyCode,
        String detail
) {
}
