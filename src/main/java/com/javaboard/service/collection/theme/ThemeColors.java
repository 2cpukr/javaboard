package com.javaboard.service.collection.theme;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds the colours in a theme's code: shadcn/ui ({@code --background}, {@code --primary}... with a {@code .dark}
 * block; what tweakcn.com gives) and daisyUI 5 ({@code --color-base-100}... in {@code @plugin "daisyui/theme"} blocks).
 * Only declarations of plain colours are looked at; everything else in the code is ignored and never kept.
 */
final class ThemeColors {

    private static final Pattern DECLARATION = Pattern.compile("--([a-z0-9-]{1,40}+)\\s*+:([^;{}]{1,80}+)");
    private static final Pattern DARK_BLOCK = Pattern.compile("\\.dark\\b|data-theme=[\"']?dark");
    private static final Pattern DARK_SCHEME = Pattern.compile("color-scheme\\s*:\\s*[\"']?dark");

    private ThemeColors() {
    }

    /** The light and the dark colours found, each only when complete; the light ones first. */
    static List<CollectionPalette> of(String code) {
        var light = new HashMap<String, CssColor>();
        var dark = new HashMap<String, CssColor>();
        eachBlock(code, (selector, declarations) -> {
            boolean isDark = DARK_BLOCK.matcher(selector).find() || DARK_SCHEME.matcher(declarations).find();
            read(declarations, isDark ? dark : light);
        });
        return of(light, dark);
    }

    /**
     * Hands over what stands before each innermost pair of braces and inside it (code without braces as one block), in
     * one pass over the text, comments left out.
     */
    private static void eachBlock(String code, BiConsumer<String, String> block) {
        var text = new StringBuilder();
        var selector = "";
        boolean braces = false;
        for (int at = 0; at < code.length(); at++) {
            char now = code.charAt(at);
            if (now == '/' && code.startsWith("/*", at)) {
                int end = code.indexOf("*/", at + 2);
                at = end < 0 ? code.length() : end + 1;
            } else if (now == '{') {
                braces = true;
                selector = text.toString();
                text.setLength(0);
            } else if (now == '}') {
                block.accept(selector, text.toString());
                selector = "";
                text.setLength(0);
            } else {
                text.append(now);
            }
        }
        if (!braces) {
            block.accept("", text.toString());
        }
    }

    /** {@link #of(String)} for colours already told apart ({@code background: "oklch(...)"}). */
    static List<CollectionPalette> of(Map<String, String> light, Map<String, String> dark) {
        return of(parsed(light), new HashMap<>(parsed(dark)));
    }

    private static Map<String, CssColor> parsed(Map<String, String> colors) {
        var parsed = new HashMap<String, CssColor>();
        colors.forEach((name, value) -> CssColor.parse(value).ifPresent(color -> parsed.put(name, color)));
        return parsed;
    }

    private static List<CollectionPalette> of(Map<String, CssColor> light, HashMap<String, CssColor> dark) {
        if (!dark.isEmpty()) {
            // A dark block names only what differs from the light one.
            light.forEach(dark::putIfAbsent);
        }
        return Stream.of(light, dark).flatMap(colors -> palette(colors).stream()).distinct().toList();
    }

    private static void read(String declarations, Map<String, CssColor> into) {
        var found = DECLARATION.matcher(declarations);
        while (found.find()) {
            CssColor.parse(found.group(2)).ifPresent(color -> into.putIfAbsent(found.group(1), color));
        }
    }

    private static Optional<CollectionPalette> palette(Map<String, CssColor> colors) {
        return palette(colors, "background", "card", "foreground", "primary", "primary-foreground", "border")
                .or(() -> palette(colors, "color-base-200", "color-base-100", "color-base-content", "color-primary",
                        "color-primary-content", "color-base-300"));
    }

    private static Optional<CollectionPalette> palette(Map<String, CssColor> colors, String... names) {
        var found = new LinkedHashMap<String, CssColor>();
        for (var name : names) {
            if (colors.containsKey(name)) {
                found.put(name, colors.get(name));
            }
        }
        var white = new CssColor(1, 1, 1, 1);
        var either = found.getOrDefault(names[0], found.get(names[1]));
        if (either == null || !found.containsKey(names[2]) || !found.containsKey(names[3])) {
            return Optional.empty();
        }
        var background = either.on(white);
        var card = found.getOrDefault(names[1], either).on(background);
        var text = found.get(names[2]).on(card);
        var primary = found.get(names[3]).on(card);
        var onPrimary = found.getOrDefault(names[4], card).on(primary);
        var border = found.containsKey(names[5]) ? found.get(names[5]).on(card) : card.mix(text, 0.12);
        return Optional.of(CollectionPalette.of(background, card, text, primary, onPrimary, border));
    }
}
