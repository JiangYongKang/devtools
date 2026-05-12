package com.devtools.unitconv;

import java.math.BigDecimal;

public record UnitConvertResult(

        BigDecimal sourceValue,
        String sourceUnit,
        BigDecimal targetValue,
        String targetUnit,
        String formattedValue,
        String sourceUnitCanonical,
        String targetUnitCanonical
) {
}
