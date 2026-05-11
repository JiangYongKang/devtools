package com.devtools.color;

public record ColorConvertResult(
        String originalColor,
        ColorNotation originalNotation,
        ColorNotation targetNotation,
        String convertedColor,
        ColorData normalizedColor,
        HexOutput hex,
        RgbOutput rgb,
        HslOutput hsl
) {

    public record HexOutput(
            String hex,
            String hex6,
            String hex8
    ) {}

    public record RgbOutput(
            String rgb,
            String rgba,
            int r,
            int g,
            int b,
            double alpha
    ) {}

    public record HslOutput(
            String hsl,
            String hsla,
            double h,
            double s,
            double l,
            double alpha
    ) {}
}
