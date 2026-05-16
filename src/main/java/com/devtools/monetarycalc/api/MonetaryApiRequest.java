package com.devtools.monetarycalc.api;

import java.math.BigDecimal;
import java.util.List;

public record MonetaryApiRequest(
        String operation,
        String currencyCode,
        String amount,
        String operandAmount,
        String operandCurrency,
        String multiplier,
        String divisor,
        String rateValue,
        String rateFromCurrency,
        String rateToCurrency,
        String taxRateValue,
        String taxRateType,
        List<ChainOperation> chainOperations,
        String roundingMode,
        Integer resultScale,
        Integer intermediateScale,
        Boolean includeStepDetails
) {
    public record ChainOperation(
            String type,
            String amount,
            String currency,
            String multiplier,
            String rateValue,
            String rateFrom,
            String rateTo,
            String taxRateValue,
            String taxRateType,
            Boolean roundAtStep
    ) {
    }
}
