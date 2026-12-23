package com.javaboard.service.collection.theme;

import java.io.Serializable;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The colours kept of an imported theme, six hex digits each: behind the page, cards, text, the main colour, text on
 * it and lines. {@link #code} is how they are stored and sent back by forms; {@link #of} takes nothing but that shape,
 * so what goes into the stylesheet ({@link #css}) is always plain colours.
 */
public record CollectionPalette(String background, String card, String text, String primary, String onPrimary,
                                String border) implements Serializable {

    private static final Pattern CODE = Pattern.compile("[0-9a-f]{6}(-[0-9a-f]{6}){5}");
    /** The contrast body text needs (WCAG AAA: the pages also write in paler shades of it) and text on buttons (AA). */
    static final double TEXT_CONTRAST = 7;
    static final double BUTTON_CONTRAST = 4.5;
    private static final CssColor BLACK = new CssColor(0, 0, 0, 1);
    private static final CssColor WHITE = new CssColor(1, 1, 1, 1);

    static CollectionPalette of(CssColor background, CssColor card, CssColor text, CssColor primary, CssColor onPrimary,
                                CssColor border) {
        return new CollectionPalette(background.hex(), card.hex(), text.hex(), primary.hex(), onPrimary.hex(), border.hex());
    }

    /** The palette a form or the database holds; empty for anything else. */
    public static Optional<CollectionPalette> of(String code) {
        if (code == null || !CODE.matcher(code).matches()) {
            return Optional.empty();
        }
        var colors = code.split("-");
        return Optional.of(new CollectionPalette(colors[0], colors[1], colors[2], colors[3], colors[4], colors[5]));
    }

    public String code() {
        return Stream.of(background, card, text, primary, onPrimary, border).reduce((left, right) -> left + "-" + right)
                .orElseThrow();
    }

    /**
     * The same colours with text one can read: the text moved toward black or white only as far as needed. Backgrounds
     * stay, unless no text could be read on both; the card's colour is then behind the page too.
     */
    public CollectionPalette readable() {
        var card = CssColor.ofHex(this.card);
        var page = CssColor.ofHex(background);
        boolean both = Stream.of(BLACK, WHITE).anyMatch(ink -> reads(ink, List.of(card, page), BUTTON_CONTRAST));
        var behind = both ? page : card;
        return new CollectionPalette(behind.hex(), this.card, readable(CssColor.ofHex(text), List.of(card, behind), TEXT_CONTRAST),
                primary, readable(CssColor.ofHex(onPrimary), List.of(CssColor.ofHex(primary)), BUTTON_CONTRAST), border);
    }

    private static String readable(CssColor ink, List<CssColor> behind, double contrast) {
        var end = Stream.of(BLACK, WHITE).max(Comparator.comparingDouble(color -> least(color, behind))).orElseThrow();
        for (int step = 0; step < 50; step++) {
            // Checked as it will be stored: rounded to hex.
            var tried = CssColor.ofHex(ink.mix(end, step / 50d).hex());
            if (reads(tried, behind, contrast)) {
                return tried.hex();
            }
        }
        return end.hex();
    }

    private static boolean reads(CssColor ink, List<CssColor> behind, double contrast) {
        return least(ink, behind) >= contrast;
    }

    private static double least(CssColor ink, List<CssColor> behind) {
        return behind.stream().mapToDouble(ink::contrast).min().orElseThrow();
    }

    /** Whether the cards are darker than their text. */
    public boolean dark() {
        return CssColor.ofHex(card).contrast(WHITE) > CssColor.ofHex(card).contrast(BLACK);
    }

    /**
     * The rule that gives an element with {@code data-palette="<code>"} (beside {@code data-theme}, whose shades it then
     * derives from these: theme-variables.css) this palette.
     */
    public String css() {
        return ("[data-theme][data-palette=\"%s\"]{color-scheme:%s;--jb-slate-100:#%s;--jb-page:#%s;--jb-text:#%s;"
                + "--jb-primary:#%s;--pc-on-primary:#%s;--jb-slate-200:#%s;"
                + "--jb-slate-50:color-mix(in oklab,#%s 50%%,#%s)}\n")
                .formatted(code(), dark() ? "dark" : "light", background, card, text, primary, onPrimary, border,
                        background, card);
    }
}
