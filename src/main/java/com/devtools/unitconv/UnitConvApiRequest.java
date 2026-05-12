package com.devtools.unitconv;

import java.math.BigDecimal;

public record UnitConvApiRequest(
        String value,
        String sourceUnit,
        String targetUnit,
        String roundingMode,
        Integer decimalPlaces
) {

    public UnitConvertRequest toServiceRequest() {
        BigDecimal bdValue = (value != null && !value.isBlank()) ? new BigDecimal(value.trim()) : null;
        RoundingMode mode = null;
        if (roundingMode != null && !roundingMode.isBlank()) {
            mode = RoundingMode.valueOf(roundingMode.trim().toUpperCase());
        }
        return new UnitConvertRequest(
                bdValue,
                sourceUnit,
                targetUnit,
                mode,
                decimalPlaces
        );
    }
}
