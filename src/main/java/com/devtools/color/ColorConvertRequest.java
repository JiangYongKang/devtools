package com.devtools.color;

public record ColorConvertRequest(
        String color,
        ColorNotation targetNotation,
        RoundingMode roundingMode,
        ClampingMode clampingMode,
        Boolean includeAlpha
) {

    public static ColorConvertRequest of(String color, ColorNotation targetNotation) {
        return new ColorConvertRequest(color, targetNotation, RoundingMode.ROUND, ClampingMode.CLAMP, null);
    }

    public RoundingMode getRoundingModeOrDefault() {
        return roundingMode != null ? roundingMode : RoundingMode.ROUND;
    }

    public ClampingMode getClampingModeOrDefault() {
        return clampingMode != null ? clampingMode : ClampingMode.CLAMP;
    }
}
