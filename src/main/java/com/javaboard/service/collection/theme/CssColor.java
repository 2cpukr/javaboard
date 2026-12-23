package com.javaboard.service.collection.theme;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A colour written in CSS, as red, green, blue (0 to 1) and alpha: {@code #rgb}, {@code #rrggbb(aa)}, {@code rgb()},
 * {@code hsl()}, {@code oklch()} and the bare {@code "240 10% 4%"} (hue, saturation, lightness) older shadcn/ui themes
 * use. Anything else ({@code var()}, {@code calc()}, names) is not read, so only plain colours ever leave here.
 */
record CssColor(double red, double green, double blue, double alpha) {

    private static final int MAX_LENGTH = 80;
    private static final Pattern HEX = Pattern.compile("#([0-9a-f]{3,4}|[0-9a-f]{6}|[0-9a-f]{8})");
    private static final Pattern FUNCTION = Pattern.compile("(rgb|hsl|oklch)a?\\(([^()]*)\\)");
    private static final Pattern BARE_HSL = Pattern.compile("-?[0-9.]+(deg)?\\s+[0-9.]+%\\s+[0-9.]+%");
    private static final Pattern NUMBER = Pattern.compile("-?(\\d{1,9}(\\.\\d{0,20})?|\\.\\d{1,20})");

    static CssColor ofHex(String sixDigits) {
        int value = Integer.parseInt(sixDigits, 16);
        return new CssColor((value >> 16 & 255) / 255d, (value >> 8 & 255) / 255d, (value & 255) / 255d, 1);
    }

    static Optional<CssColor> parse(String css) {
        if (css == null || css.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        var text = css.strip().toLowerCase(Locale.ROOT);
        if (HEX.matcher(text).matches()) {
            return Optional.of(hex(text.substring(1)));
        }
        if (BARE_HSL.matcher(text).matches()) {
            return function("hsl", text);
        }
        var function = FUNCTION.matcher(text);
        return function.matches() ? function(function.group(1), function.group(2)) : Optional.empty();
    }

    private static CssColor hex(String digits) {
        var full = digits.length() > 4 ? digits : digits.replaceAll(".", "$0$0");
        var color = ofHex(full.substring(0, 6));
        return full.length() == 6 ? color
                : new CssColor(color.red, color.green, color.blue, Integer.parseInt(full.substring(6), 16) / 255d);
    }

    private static Optional<CssColor> function(String name, String arguments) {
        var parts = arguments.replace(',', ' ').replace("/", " ").strip().split("\\s+");
        if (parts.length < 3 || parts.length > 4) {
            return Optional.empty();
        }
        var alpha = parts.length == 4 ? share(parts[3], 1) : Optional.of(1d);
        var values = switch (name) {
            case "rgb" -> three(share(parts[0], 255), share(parts[1], 255), share(parts[2], 255));
            case "hsl" -> three(hue(parts[0]), share(parts[1], 100), share(parts[2], 100)).map(CssColor::hsl);
            // Chroma as a percentage is of 0.4.
            default -> three(share(parts[0], 1), parts[1].endsWith("%") ? share(parts[1], 1).map(part -> part * 0.4)
                    : share(parts[1], 1), hue(parts[2])).map(CssColor::oklch);
        };
        return alpha.flatMap(opacity -> values.map(rgb -> new CssColor(clamp(rgb[0]), clamp(rgb[1]), clamp(rgb[2]),
                clamp(opacity))));
    }

    private static Optional<double[]> three(Optional<Double> first, Optional<Double> second, Optional<Double> third) {
        return first.isEmpty() || second.isEmpty() || third.isEmpty() ? Optional.empty()
                : Optional.of(new double[] {first.get(), second.get(), third.get()});
    }

    /** A number out of {@code whole}, or a percentage, as 0 to 1. */
    private static Optional<Double> share(String text, double whole) {
        return text.endsWith("%") ? number(text.substring(0, text.length() - 1)).map(value -> value / 100)
                : number(text).map(value -> value / whole);
    }

    private static Optional<Double> hue(String text) {
        return "none".equals(text) ? Optional.of(0d)
                : number(text.endsWith("deg") ? text.substring(0, text.length() - 3) : text);
    }

    private static Optional<Double> number(String text) {
        return NUMBER.matcher(text).matches() ? Optional.of(Double.parseDouble(text)) : Optional.empty();
    }

    private static double[] hsl(double[] hsl) {
        double lightness = clamp(hsl[2]);
        double reach = clamp(hsl[1]) * Math.min(lightness, 1 - lightness);
        var rgb = new double[3];
        var offsets = new int[] {0, 8, 4};
        for (int at = 0; at < 3; at++) {
            double k = ((offsets[at] + hsl[0] / 30) % 12 + 12) % 12;
            rgb[at] = lightness - reach * Math.max(-1, Math.min(Math.min(k - 3, 9 - k), 1));
        }
        return rgb;
    }

    /** The published OKLab to sRGB conversion (Björn Ottosson). */
    private static double[] oklch(double[] lch) {
        double a = lch[1] * Math.cos(Math.toRadians(lch[2]));
        double b = lch[1] * Math.sin(Math.toRadians(lch[2]));
        double l = cube(lch[0] + 0.3963377774 * a + 0.2158037573 * b);
        double m = cube(lch[0] - 0.1055613458 * a - 0.0638541728 * b);
        double s = cube(lch[0] - 0.0894841775 * a - 1.2914855480 * b);
        return new double[] {gamma(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s),
                gamma(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s),
                gamma(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s)};
    }

    private static double cube(double value) {
        return value * value * value;
    }

    private static double gamma(double linear) {
        return linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow(linear, 1 / 2.4) - 0.055;
    }

    private static double clamp(double value) {
        return Math.clamp(value, 0d, 1d);
    }

    /** This colour as it looks on an opaque one. */
    CssColor on(CssColor below) {
        return mix(below, 1 - alpha);
    }

    /** {@code share} of the way from this colour to another, opaque. */
    CssColor mix(CssColor other, double share) {
        return new CssColor(red + (other.red - red) * share, green + (other.green - green) * share,
                blue + (other.blue - blue) * share, 1);
    }

    /** WCAG's contrast ratio of two opaque colours, 1 to 21. */
    double contrast(CssColor other) {
        double one = luminance();
        double two = other.luminance();
        return (Math.max(one, two) + 0.05) / (Math.min(one, two) + 0.05);
    }

    private double luminance() {
        return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue);
    }

    private static double linear(double value) {
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    /** Six lower-case hex digits, without {@code #}. */
    String hex() {
        return String.format(Locale.ROOT, "%02x%02x%02x", Math.round(red * 255), Math.round(green * 255), Math.round(blue * 255));
    }
}
