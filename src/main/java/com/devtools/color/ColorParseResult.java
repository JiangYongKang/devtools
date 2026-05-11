package com.devtools.color;

public record ColorParseResult(
        boolean valid,
        String originalColor,
        ColorNotation notation,
        ColorData normalizedColor,
        ColorConvertResult.HexOutput hex,
        ColorConvertResult.RgbOutput rgb,
        ColorConvertResult.HslOutput hsl,
        String errorCode,
        String errorMessage
) {

    public static ColorParseResult valid(
            String originalColor,
            ColorNotation notation,
            ColorData normalizedColor,
            ColorConvertResult.HexOutput hex,
            ColorConvertResult.RgbOutput rgb,
            ColorConvertResult.HslOutput hsl
    ) {
        return new ColorParseResult(true, originalColor, notation, normalizedColor, hex, rgb, hsl, null, null);
    }

    public static ColorParseResult invalid(
            String originalColor,
            String errorCode,
            String errorMessage
    ) {
        return new ColorParseResult(false, originalColor, null, null, null, null, null, errorCode, errorMessage);
    }
}
