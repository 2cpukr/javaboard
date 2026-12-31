package com.javaboard.service.linksummary;

import org.springframework.web.util.HtmlUtils;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The words of a web page, for the AI only (never shown): its title and its text without scripts, menus and other parts
 * around the article. The description a site gives of itself ({@code og:}) is not used: it is mostly an advertisement
 * (user decision 2026-12-29). Reads the page once from start to end, however it is broken.
 */
record PageText(String title, String text) {

    static final int MAX_TEXT = 8000;
    /** What is sent for "한국어로 자세히 보기", which tells more of the page. */
    static final int MAX_DETAIL_TEXT = 20_000;
    static final int MAX_TITLE = 300;
    /** With less than this there is no article: a page written by scripts, a login screen, a check for bots. */
    static final int MIN_TEXT = 150;

    private static final Set<String> LEFT_OUT = Set.of("script", "style", "noscript", "template", "svg", "iframe", "select",
            "button", "nav", "header", "footer", "aside", "form");

    static PageText of(String html) {
        return of(html, MAX_TEXT);
    }

    static PageText of(String html, int max) {
        var lower = lower(html);
        var title = clean(between(html, lower, "title"), MAX_TITLE);
        var article = clean(words(between(html, lower, "article"), max), max);
        return new PageText(title, article.length() >= MIN_TEXT ? article : clean(words(html, max), max));
    }

    /** The words of the first {@code <p>}: where a site's embed code has the post. */
    static String firstParagraph(String html) {
        return clean(words(between(html, lower(html), "p"), MAX_TEXT), MAX_TEXT);
    }

    /** Not in Korean: fewer than one letter in ten is Hangul (a Korean page may quote a lot of code or English). */
    boolean foreign() {
        long letters = text.codePoints().filter(Character::isLetter).count();
        return text.codePoints().filter(letter -> letter >= 0xAC00 && letter <= 0xD7A3).count() * 10 < letters;
    }

    boolean readable() {
        return text.length() >= MIN_TEXT;
    }

    /** Letter by letter, so every place in it is the same place in the page. */
    private static String lower(String html) {
        var letters = html.toCharArray();
        for (int i = 0; i < letters.length; i++) {
            letters[i] = letters[i] < 128 ? Character.toLowerCase(letters[i]) : letters[i];
        }
        return new String(letters);
    }

    /** What is inside the first element of this name; "" when there is none. */
    private static String between(String html, String lower, String name) {
        int open = lower.indexOf("<" + name);
        int from = open < 0 ? -1 : lower.indexOf('>', open);
        int to = from < 0 ? -1 : lower.indexOf("</" + name, from);
        return to < 0 ? "" : html.substring(from + 1, to);
    }

    /** The text between the tags. */
    private static String words(String html, int max) {
        var lower = lower(html);
        var out = new StringBuilder();
        var neverClosed = new HashSet<String>();
        int at = 0;
        while (at < html.length() && out.length() < max * 4) {
            int tag = html.indexOf('<', at);
            if (tag < 0) {
                out.append(html, at, html.length());
                break;
            }
            out.append(html, at, tag).append(' ');
            if (lower.startsWith("<!--", tag)) {
                int end = lower.indexOf("-->", tag);
                at = end < 0 ? html.length() : end + 3;
                continue;
            }
            int end = html.indexOf('>', tag);
            if (end < 0) {
                break;
            }
            at = end + 1;
            var name = name(lower, tag + 1);
            // One search to the end for each name at most, so a page of unclosed tags is not read over and over.
            if (LEFT_OUT.contains(name) && !neverClosed.contains(name)) {
                int close = lower.indexOf("</" + name, at);
                if (close < 0) {
                    neverClosed.add(name);
                } else {
                    at = close;
                }
            }
        }
        return out.toString();
    }

    private static String name(String lower, int from) {
        int to = from;
        while (to < lower.length() && to - from < 12 && Character.isLetterOrDigit(lower.charAt(to))) {
            to++;
        }
        return lower.substring(from, to).toLowerCase(Locale.ROOT);
    }

    private static String clean(String text, int max) {
        var shown = HtmlUtils.htmlUnescape(text).replaceAll("[\\s\\p{Cntrl}\\p{Z}]+", " ").strip();
        return shown.length() > max ? shown.substring(0, max) : shown;
    }
}
