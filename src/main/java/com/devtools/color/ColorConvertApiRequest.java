package com.devtools.color;

public record ColorConvertApiRequest(
        String color,
        String targetNotation,
        String roundingMode,
        String clampingMode,
        Boolean includeAlpha
) {

    public ColorConvertRequest toServiceRequest() {
        ColorNotation notation = ColorNotation.fromValue(targetNotation);
        if (notation == null) {
            throw new IllegalArgumentException("Invalid targetNotation: " + targetNotation);
        }
        return new ColorConvertRequest(
                color,
                notation,
                RoundingMode.fromValue(roundingMode),
                ClampingMode.fromValue(clampingMode),
                includeAlpha
        );
    }
}
