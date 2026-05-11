package com.devtools.color;

public record ColorData(
        double r,
        double g,
        double b,
        double a
) {

    public static ColorData fromRgb(double r, double g, double b) {
        return new ColorData(r, g, b, 1.0);
    }

    public static ColorData fromRgba(double r, double g, double b, double a) {
        return new ColorData(r, g, b, a);
    }

    public static ColorData fromHsl(double h, double s, double l) {
        return fromHsla(h, s, l, 1.0);
    }

    public static ColorData fromHsla(double h, double s, double l, double a) {
        double normalizedH = normalizeHue(h);
        double r, g, b;

        if (s == 0) {
            r = g = b = l;
        } else {
            double c = (1 - Math.abs(2 * l - 1)) * s;
            double x = c * (1 - Math.abs((normalizedH / 60) % 2 - 1));
            double m = l - c / 2;

            if (normalizedH < 60) {
                r = c; g = x; b = 0;
            } else if (normalizedH < 120) {
                r = x; g = c; b = 0;
            } else if (normalizedH < 180) {
                r = 0; g = c; b = x;
            } else if (normalizedH < 240) {
                r = 0; g = x; b = c;
            } else if (normalizedH < 300) {
                r = x; g = 0; b = c;
            } else {
                r = c; g = 0; b = x;
            }

            r += m;
            g += m;
            b += m;
        }

        return new ColorData(r, g, b, a);
    }

    private static double normalizeHue(double h) {
        double normalized = h % 360;
        if (normalized < 0) {
            normalized += 360;
        }
        return normalized;
    }

    public double[] toHsl() {
        double max = Math.max(r, Math.max(g, b));
        double min = Math.min(r, Math.min(g, b));
        double h, s, l = (max + min) / 2;

        if (max == min) {
            h = s = 0;
        } else {
            double d = max - min;
            s = l > 0.5 ? d / (2 - max - min) : d / (max + min);

            if (max == r) {
                h = ((g - b) / d + (g < b ? 6 : 0)) / 6;
            } else if (max == g) {
                h = ((b - r) / d + 2) / 6;
            } else {
                h = ((r - g) / d + 4) / 6;
            }
            h *= 360;
        }

        return new double[]{h, s, l};
    }

    public ColorData withAlpha(double alpha) {
        return new ColorData(r, g, b, alpha);
    }
}
