package com.devtools.color;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ColorService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_FORMAT = "INVALID_FORMAT";
    private static final String ERROR_CODE_OUT_OF_RANGE = "OUT_OF_RANGE";
    private static final String ERROR_CODE_BATCH_SIZE_EXCEEDED = "BATCH_SIZE_EXCEEDED";

    private static final int MAX_BATCH_SIZE = 100;

    private static final Pattern HEX3_PATTERN = Pattern.compile("^#([0-9a-fA-F]{3})$");
    private static final Pattern HEX4_PATTERN = Pattern.compile("^#([0-9a-fA-F]{4})$");
    private static final Pattern HEX6_PATTERN = Pattern.compile("^#([0-9a-fA-F]{6})$");
    private static final Pattern HEX8_PATTERN = Pattern.compile("^#([0-9a-fA-F]{8})$");
    private static final Pattern RGB_PATTERN = Pattern.compile(
            "^rgb\\s*\\(\\s*(-?\\d+\\.?\\d*%?)\\s*,\\s*(-?\\d+\\.?\\d*%?)\\s*,\\s*(-?\\d+\\.?\\d*%?)\\s*\\)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern RGBA_PATTERN = Pattern.compile(
            "^rgba\\s*\\(\\s*(-?\\d+\\.?\\d*%?)\\s*,\\s*(-?\\d+\\.?\\d*%?)\\s*,\\s*(-?\\d+\\.?\\d*%?)\\s*,\\s*(-?\\d+\\.?\\d*%?)\\s*\\)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern HSL_PATTERN = Pattern.compile(
            "^hsl\\s*\\(\\s*(-?\\d+\\.?\\d*)\\s*,\\s*(-?\\d+\\.?\\d*)%?\\s*,\\s*(-?\\d+\\.?\\d*)%?\\s*\\)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern HSLA_PATTERN = Pattern.compile(
            "^hsla\\s*\\(\\s*(-?\\d+\\.?\\d*)\\s*,\\s*(-?\\d+\\.?\\d*)%?\\s*,\\s*(-?\\d+\\.?\\d*)%?\\s*,\\s*(-?\\d+\\.?\\d*%?)\\s*\\)$",
            Pattern.CASE_INSENSITIVE
    );

    public ColorParseResult parse(String color) {
        if (color == null) {
            return ColorParseResult.invalid(null, ERROR_CODE_NULL_INPUT, "Color cannot be null");
        }
        String trimmed = color.trim();
        if (trimmed.isEmpty()) {
            return ColorParseResult.invalid(color, ERROR_CODE_EMPTY_INPUT, "Color cannot be empty");
        }

        try {
            ParsedColor parsed = parseColor(trimmed);
            ColorData data = parsed.data();
            ColorConvertResult.HexOutput hex = buildHexOutput(data);
            ColorConvertResult.RgbOutput rgb = buildRgbOutput(data, RoundingMode.ROUND);
            ColorConvertResult.HslOutput hsl = buildHslOutput(data);
            return ColorParseResult.valid(
                    trimmed,
                    parsed.notation(),
                    data,
                    hex,
                    rgb,
                    hsl
            );
        } catch (ColorException e) {
            return ColorParseResult.invalid(trimmed, e.getErrorCode(), e.getMessage());
        }
    }

    public ColorConvertResult convert(ColorConvertRequest request) {
        if (request == null) {
            throw new ColorException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.color() == null) {
            throw new ColorException(ERROR_CODE_NULL_INPUT, "Color cannot be null");
        }
        if (request.targetNotation() == null) {
            throw new ColorException(ERROR_CODE_NULL_INPUT, "Target notation cannot be null");
        }

        String trimmedColor = request.color().trim();
        if (trimmedColor.isEmpty()) {
            throw new ColorException(ERROR_CODE_EMPTY_INPUT, "Color cannot be empty");
        }

        ParsedColor parsed = parseColor(trimmedColor);
        ColorData data = parsed.data();

        boolean includeAlpha = shouldIncludeAlpha(request.includeAlpha(), parsed.notation(), request.targetNotation());
        if (!includeAlpha) {
            data = data.withAlpha(1.0);
        }

        if (request.getClampingModeOrDefault() == ClampingMode.REJECT) {
            validateRange(data, parsed.notation());
        } else {
            data = clampData(data);
        }

        ColorData finalData = data;
        RoundingMode roundingMode = request.getRoundingModeOrDefault();

        String convertedColor = formatAsNotation(finalData, request.targetNotation(), roundingMode, includeAlpha);
        ColorConvertResult.HexOutput hexOutput = buildHexOutput(finalData);
        ColorConvertResult.RgbOutput rgbOutput = buildRgbOutput(finalData, roundingMode);
        ColorConvertResult.HslOutput hslOutput = buildHslOutput(finalData);

        return new ColorConvertResult(
                trimmedColor,
                parsed.notation(),
                request.targetNotation(),
                convertedColor,
                finalData,
                hexOutput,
                rgbOutput,
                hslOutput
        );
    }

    public ColorBatchResult batchConvert(ColorBatchRequest request) {
        if (request == null || request.items() == null) {
            throw new ColorException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        if (request.items().size() > MAX_BATCH_SIZE) {
            throw new ColorException(ERROR_CODE_BATCH_SIZE_EXCEEDED,
                    "Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }

        List<ColorBatchResult.BatchResultItem> items = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;
        boolean failFast = request.isFailFast();

        for (int i = 0; i < request.items().size(); i++) {
            ColorConvertRequest itemRequest = request.items().get(i);
            try {
                ColorConvertResult result = convert(itemRequest);
                items.add(new ColorBatchResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (ColorException e) {
                items.add(new ColorBatchResult.BatchResultItem(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (failFast) {
                    break;
                }
            }
        }

        return new ColorBatchResult(
                failureCount == 0,
                request.items().size(),
                successCount,
                failureCount,
                items
        );
    }

    private ParsedColor parseColor(String color) {
        String lower = color.toLowerCase();

        Matcher hex8Matcher = HEX8_PATTERN.matcher(color);
        if (hex8Matcher.matches()) {
            String hex = hex8Matcher.group(1);
            int r = Integer.parseInt(hex.substring(0, 2), 16);
            int g = Integer.parseInt(hex.substring(2, 4), 16);
            int b = Integer.parseInt(hex.substring(4, 6), 16);
            int a = Integer.parseInt(hex.substring(6, 8), 16);
            return new ParsedColor(
                    ColorNotation.HEX,
                    ColorData.fromRgba(r / 255.0, g / 255.0, b / 255.0, a / 255.0)
            );
        }

        Matcher hex6Matcher = HEX6_PATTERN.matcher(color);
        if (hex6Matcher.matches()) {
            String hex = hex6Matcher.group(1);
            int r = Integer.parseInt(hex.substring(0, 2), 16);
            int g = Integer.parseInt(hex.substring(2, 4), 16);
            int b = Integer.parseInt(hex.substring(4, 6), 16);
            return new ParsedColor(
                    ColorNotation.HEX,
                    ColorData.fromRgb(r / 255.0, g / 255.0, b / 255.0)
            );
        }

        Matcher hex4Matcher = HEX4_PATTERN.matcher(color);
        if (hex4Matcher.matches()) {
            String hex = hex4Matcher.group(1);
            int r = Integer.parseInt("" + hex.charAt(0) + hex.charAt(0), 16);
            int g = Integer.parseInt("" + hex.charAt(1) + hex.charAt(1), 16);
            int b = Integer.parseInt("" + hex.charAt(2) + hex.charAt(2), 16);
            int a = Integer.parseInt("" + hex.charAt(3) + hex.charAt(3), 16);
            return new ParsedColor(
                    ColorNotation.HEX,
                    ColorData.fromRgba(r / 255.0, g / 255.0, b / 255.0, a / 255.0)
            );
        }

        Matcher hex3Matcher = HEX3_PATTERN.matcher(color);
        if (hex3Matcher.matches()) {
            String hex = hex3Matcher.group(1);
            int r = Integer.parseInt("" + hex.charAt(0) + hex.charAt(0), 16);
            int g = Integer.parseInt("" + hex.charAt(1) + hex.charAt(1), 16);
            int b = Integer.parseInt("" + hex.charAt(2) + hex.charAt(2), 16);
            return new ParsedColor(
                    ColorNotation.HEX,
                    ColorData.fromRgb(r / 255.0, g / 255.0, b / 255.0)
            );
        }

        Matcher rgbaMatcher = RGBA_PATTERN.matcher(lower);
        if (rgbaMatcher.matches()) {
            double r = parseColorValue(rgbaMatcher.group(1), 255);
            double g = parseColorValue(rgbaMatcher.group(2), 255);
            double b = parseColorValue(rgbaMatcher.group(3), 255);
            double a = parseAlphaValue(rgbaMatcher.group(4));
            return new ParsedColor(
                    ColorNotation.RGBA,
                    ColorData.fromRgba(r, g, b, a)
            );
        }

        Matcher rgbMatcher = RGB_PATTERN.matcher(lower);
        if (rgbMatcher.matches()) {
            double r = parseColorValue(rgbMatcher.group(1), 255);
            double g = parseColorValue(rgbMatcher.group(2), 255);
            double b = parseColorValue(rgbMatcher.group(3), 255);
            return new ParsedColor(
                    ColorNotation.RGB,
                    ColorData.fromRgb(r, g, b)
            );
        }

        Matcher hslaMatcher = HSLA_PATTERN.matcher(lower);
        if (hslaMatcher.matches()) {
            double h = Double.parseDouble(hslaMatcher.group(1));
            double s = Double.parseDouble(hslaMatcher.group(2)) / 100.0;
            double l = Double.parseDouble(hslaMatcher.group(3)) / 100.0;
            double a = parseAlphaValue(hslaMatcher.group(4));
            return new ParsedColor(
                    ColorNotation.HSLA,
                    ColorData.fromHsla(h, s, l, a)
            );
        }

        Matcher hslMatcher = HSL_PATTERN.matcher(lower);
        if (hslMatcher.matches()) {
            double h = Double.parseDouble(hslMatcher.group(1));
            double s = Double.parseDouble(hslMatcher.group(2)) / 100.0;
            double l = Double.parseDouble(hslMatcher.group(3)) / 100.0;
            return new ParsedColor(
                    ColorNotation.HSL,
                    ColorData.fromHsl(h, s, l)
            );
        }

        throw new ColorException(ERROR_CODE_INVALID_FORMAT, "Unrecognized color format: " + color);
    }

    private double parseColorValue(String value, double maxValue) {
        if (value.endsWith("%")) {
            return Double.parseDouble(value.substring(0, value.length() - 1)) / 100.0;
        }
        return Double.parseDouble(value) / maxValue;
    }

    private double parseAlphaValue(String value) {
        if (value.endsWith("%")) {
            return Double.parseDouble(value.substring(0, value.length() - 1)) / 100.0;
        }
        return Double.parseDouble(value);
    }

    private void validateRange(ColorData data, ColorNotation notation) {
        if (data.r() < 0 || data.r() > 1 ||
            data.g() < 0 || data.g() > 1 ||
            data.b() < 0 || data.b() > 1) {
            throw new ColorException(ERROR_CODE_OUT_OF_RANGE,
                    "RGB values out of range [0, 1] with reject clamping mode");
        }
        if (data.a() < 0 || data.a() > 1) {
            throw new ColorException(ERROR_CODE_OUT_OF_RANGE,
                    "Alpha value out of range [0, 1] with reject clamping mode");
        }
    }

    private ColorData clampData(ColorData data) {
        return new ColorData(
                Math.max(0, Math.min(1, data.r())),
                Math.max(0, Math.min(1, data.g())),
                Math.max(0, Math.min(1, data.b())),
                Math.max(0, Math.min(1, data.a()))
        );
    }

    private boolean shouldIncludeAlpha(Boolean explicitInclude, ColorNotation source, ColorNotation target) {
        if (explicitInclude != null) {
            return explicitInclude;
        }
        return target.hasAlpha();
    }

    private String formatAsNotation(ColorData data, ColorNotation notation, RoundingMode rounding, boolean includeAlpha) {
        return switch (notation) {
            case HEX -> formatHex(data, includeAlpha);
            case RGB -> formatRgb(data, rounding, false);
            case RGBA -> formatRgb(data, rounding, true);
            case HSL -> formatHsl(data, false);
            case HSLA -> formatHsl(data, true);
        };
    }

    private String formatHex(ColorData data, boolean includeAlpha) {
        if (includeAlpha || data.a() < 1.0) {
            int r = (int) Math.round(data.r() * 255);
            int g = (int) Math.round(data.g() * 255);
            int b = (int) Math.round(data.b() * 255);
            int a = (int) Math.round(data.a() * 255);
            return String.format("#%02x%02x%02x%02x", r, g, b, a);
        } else {
            int r = (int) Math.round(data.r() * 255);
            int g = (int) Math.round(data.g() * 255);
            int b = (int) Math.round(data.b() * 255);
            return String.format("#%02x%02x%02x", r, g, b);
        }
    }

    private String formatRgb(ColorData data, RoundingMode rounding, boolean includeAlpha) {
        int r = roundToInt(data.r() * 255, rounding);
        int g = roundToInt(data.g() * 255, rounding);
        int b = roundToInt(data.b() * 255, rounding);

        if (includeAlpha) {
            return String.format("rgba(%d, %d, %d, %s)", r, g, b, formatAlpha(data.a()));
        }
        return String.format("rgb(%d, %d, %d)", r, g, b);
    }

    private String formatHsl(ColorData data, boolean includeAlpha) {
        double[] hsl = data.toHsl();
        double h = hsl[0];
        int s = (int) Math.round(hsl[1] * 100);
        int l = (int) Math.round(hsl[2] * 100);

        if (includeAlpha) {
            return String.format("hsla(%.1f, %d%%, %d%%, %s)", h, s, l, formatAlpha(data.a()));
        }
        return String.format("hsl(%.1f, %d%%, %d%%)", h, s, l);
    }

    private String formatAlpha(double alpha) {
        if (alpha == 1.0) {
            return "1";
        }
        String formatted = String.format("%.2f", alpha);
        if (formatted.startsWith("0.") && formatted.length() > 2) {
            return formatted.substring(1);
        }
        return formatted;
    }

    private int roundToInt(double value, RoundingMode mode) {
        return switch (mode) {
            case ROUND -> (int) Math.round(value);
            case FLOOR -> (int) Math.floor(value);
            case CEIL -> (int) Math.ceil(value);
            case TRUNCATE -> (int) value;
        };
    }

    private ColorConvertResult.HexOutput buildHexOutput(ColorData data) {
        int r = (int) Math.round(data.r() * 255);
        int g = (int) Math.round(data.g() * 255);
        int b = (int) Math.round(data.b() * 255);
        int a = (int) Math.round(data.a() * 255);

        String hex6 = String.format("#%02x%02x%02x", r, g, b);
        String hex8 = String.format("#%02x%02x%02x%02x", r, g, b, a);
        String hex = (data.a() < 1.0) ? hex8 : hex6;

        return new ColorConvertResult.HexOutput(hex, hex6, hex8);
    }

    private ColorConvertResult.RgbOutput buildRgbOutput(ColorData data, RoundingMode rounding) {
        int r = roundToInt(data.r() * 255, rounding);
        int g = roundToInt(data.g() * 255, rounding);
        int b = roundToInt(data.b() * 255, rounding);

        String rgb = String.format("rgb(%d, %d, %d)", r, g, b);
        String rgba = String.format("rgba(%d, %d, %d, %s)", r, g, b, formatAlpha(data.a()));

        return new ColorConvertResult.RgbOutput(rgb, rgba, r, g, b, data.a());
    }

    private ColorConvertResult.HslOutput buildHslOutput(ColorData data) {
        double[] hsl = data.toHsl();
        double h = hsl[0];
        int s = (int) Math.round(hsl[1] * 100);
        int l = (int) Math.round(hsl[2] * 100);

        String hslStr = String.format("hsl(%.1f, %d%%, %d%%)", h, s, l);
        String hslaStr = String.format("hsla(%.1f, %d%%, %d%%, %s)", h, s, l, formatAlpha(data.a()));

        return new ColorConvertResult.HslOutput(hslStr, hslaStr, h, hsl[1], hsl[2], data.a());
    }

    private record ParsedColor(ColorNotation notation, ColorData data) {}
}
