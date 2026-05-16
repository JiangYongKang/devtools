package com.devtools.monetarycalc;

public enum MonetaryRoundingMode {
    HALF_EVEN,
    HALF_UP,
    HALF_DOWN,
    UP,
    DOWN,
    CEILING,
    FLOOR;

    public java.math.RoundingMode toMathRoundingMode() {
        return switch (this) {
            case HALF_EVEN -> java.math.RoundingMode.HALF_EVEN;
            case HALF_UP -> java.math.RoundingMode.HALF_UP;
            case HALF_DOWN -> java.math.RoundingMode.HALF_DOWN;
            case UP -> java.math.RoundingMode.UP;
            case DOWN -> java.math.RoundingMode.DOWN;
            case CEILING -> java.math.RoundingMode.CEILING;
            case FLOOR -> java.math.RoundingMode.FLOOR;
        };
    }
}
