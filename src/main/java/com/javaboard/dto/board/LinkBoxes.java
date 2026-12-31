package com.javaboard.dto.board;

import com.javaboard.dto.common.LinkedText;
import com.javaboard.dto.common.TextBlocks;
import org.springframework.web.util.HtmlUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Puts each {@link LinkBox} under its link where that stands alone on a line; a link inside a sentence stays as it is, so the
 * sentence can still be read.
 */
public final class LinkBoxes {

    /** A line of a web editor post that is only a link whose text is its address (as the site writes it, RichDocuments). */
    private static final Pattern ALONE = Pattern.compile(
            "(?<=<p[^>]{0,60}>|<br>)<a href=\"([^\"]{1,4000})\"[^>]{0,200}>([^<]{1,4000})</a>(?=</p>|<br>)(<br>)?");

    /** A web editor link whose text is its address, long enough to be cut on a phone. */
    private static final Pattern ADDRESS_LINK = Pattern.compile("<a href=\"([^\"<>]{25,4000})\"([^>]{0,200})>\\1</a>");

    private LinkBoxes() {
    }

    /** The addresses that stand alone on a line of the text, each once, in order. */
    public static Set<String> alone(String text) {
        var found = new LinkedHashSet<String>();
        if (text != null && text.contains("://")) {
            text.lines().map(String::strip).filter(line -> !line.isEmpty()).forEach(line -> {
                var parts = LinkedText.of(line);
                if (parts.size() == 1 && parts.getFirst().href() != null) {
                    found.add(parts.getFirst().href());
                }
            });
        }
        return found;
    }

    private static Map<String, LinkBox> byAddress(List<LinkBox> boxes) {
        return boxes.stream().collect(Collectors.toMap(LinkBox::address, Function.identity(), (first, same) -> first));
    }

    /** The blocks with their summaries under the links ({@code removal}: with what takes each off); the line's own break goes with the address. */
    static List<TextBlocks.Block> in(List<TextBlocks.Block> blocks, List<LinkBox> boxes, LinkBox.Removal removal) {
        if (boxes == null || boxes.isEmpty()) {
            return blocks;
        }
        var known = byAddress(boxes);
        return blocks.stream().map(block -> block.columns() ? block
                : new TextBlocks.Block(false, place(block.parts(), known, removal))).toList();
    }

    private static List<LinkedText.Part> place(List<LinkedText.Part> parts, Map<String, LinkBox> known,
                                               LinkBox.Removal removal) {
        var placed = new ArrayList<LinkedText.Part>();
        boolean afterBox = false;
        for (int i = 0; i < parts.size(); i++) {
            var part = parts.get(i);
            var box = part.href() == null ? null : known.get(part.href());
            if (box != null && startsLine(i == 0 ? null : parts.get(i - 1), i == 1)
                    && endsLine(i + 1 == parts.size() ? null : parts.get(i + 1), i + 2 == parts.size())) {
                placed.add(new LinkedText.Part(part.text(), part.href(), box.html(removal)));
                afterBox = true;
                continue;
            }
            var text = afterBox ? part.text().replaceFirst("^[ \\t]*\\r?\\n", "") : part.text();
            afterBox = false;
            if (!text.isEmpty()) {
                placed.add(new LinkedText.Part(text, part.href()));
            }
        }
        return placed;
    }

    /** Only spaces between the link and the line's start; {@code first}: the text before it is the block's first. */
    private static boolean startsLine(LinkedText.Part before, boolean first) {
        if (before == null) {
            return true;
        }
        int line = before.text().lastIndexOf('\n');
        return before.href() == null && (line >= 0 || first) && before.text().substring(line + 1).isBlank();
    }

    private static boolean endsLine(LinkedText.Part after, boolean last) {
        if (after == null) {
            return true;
        }
        int line = after.text().indexOf('\n');
        return after.href() == null && (line >= 0 || last) && after.text().substring(0, line < 0 ? after.text().length() : line).isBlank();
    }

    /** The web editor post's HTML with the summaries under its links. */
    static String in(String html, List<LinkBox> boxes, LinkBox.Removal removal) {
        if (html == null || boxes == null || boxes.isEmpty()) {
            return html;
        }
        var known = byAddress(boxes);
        return ALONE.matcher(html).replaceAll(link -> {
            var address = HtmlUtils.htmlUnescape(link.group(1));
            var box = address.equals(HtmlUtils.htmlUnescape(link.group(2)).strip()) ? known.get(address) : null;
            return Matcher.quoteReplacement(box == null ? link.group() : box.html(removal));
        });
    }

    /** Links whose text is their address, marked so that the page shows a long one cut short ({@code .short-address}). */
    static String shortAddresses(String html) {
        return html == null ? null : ADDRESS_LINK.matcher(html).replaceAll("<a class=\"short-address\" title=\"$1\" href=\"$1\"$2>$1</a>");
    }
}
