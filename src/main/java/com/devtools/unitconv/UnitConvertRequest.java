package com.devtools.unitconv;

import java.math.BigDecimal;

public record UnitConvertRequest(

        BigDecimal value,
        String sourceUnit,
        String targetUnit,
        RoundingMode roundingMode,
        Integer decimalPlaces
) {

    public RoundingMode getRoundingModeOrDefault() {
        return roundingMode != null ? roundingMode : RoundingMode.HALF_UP;
    }

    public int getDecimalPlacesOrDefault() {
        return decimalPlaces != null ? decimalPlaces : 2;
    }
}
