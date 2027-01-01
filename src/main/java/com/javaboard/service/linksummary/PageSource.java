package com.javaboard.service.linksummary;

import org.springframework.web.util.HtmlUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The name of the paper or site a page says it is from, in its {@code <meta>} tags: an AI that reads the article alone takes
 * the agency a photo is credited to for the paper. A portal that shows other papers' articles gives the paper as the article's
 * author and both are named, "네이버 뉴스, 매일경제", so that one knows where the link leads (user decision 2026-12-31); elsewhere
 * the author is a person and is left alone.
 */
final class PageSource {

    private static final int MAX_READ = 200_000;
    /** Two of them fit in {@code LinkSummary.MAX_SOURCE}. */
    private static final int MAX_NAME = 40;
    /** A tag with no end this near is broken, and the next one is read on its own. */
    private static final int MAX_META = 2000;
    private static final Pattern META = Pattern.compile("<meta\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME = Pattern.compile("\\b(?:property|name)\\s*=\\s*[\"']?([\\w:.-]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern CONTENT = Pattern.compile("\\bcontent\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);
    /** A portal's name for its news, as {@code og:site_name} or behind the paper's: 네이버, 네이버 뉴스, Daum | 뉴스; not 네이버 블로그. */
    private record Portal(String shown, Pattern host, Pattern name) {

        Portal(String shown, String host, String names) {
            this(shown, Pattern.compile(host), Pattern.compile("(?:" + names + ")(?:[\\s|:-]*(?:뉴스|news))?", Pattern.CASE_INSENSITIVE));
        }
    }

    private static final List<Portal> PORTALS = List.of(
            new Portal("네이버 뉴스", "(?:[a-z]+\\.)*news\\.naver\\.com", "네이버|naver"),
            new Portal("다음 뉴스", "v\\.daum\\.net|(?:[a-z]+\\.)*news\\.(?:v\\.)?daum\\.net", "다음|daum"),
            new Portal("네이트 뉴스", "(?:m\\.)?news\\.nate\\.com", "네이트|nate"),
            new Portal("줌 뉴스", "(?:m\\.)?news\\.zum\\.com", "줌|zum"));

    private PageSource() {
    }

    /**
     * "" when the page does not say.
     *
     * @param host the link's; a short link's own, so the page's words count too
     */
    static String of(String host, String html) {
        var metas = metas(html);
        var site = metas.getOrDefault("og:site_name", "");
        // "매일경제 | 네이버"
        var parts = metas.getOrDefault("og:article:author", "").split("\\|");
        var last = parts.length > 1 ? parts[parts.length - 1].strip() : "";
        var portal = PORTALS.stream().filter(one -> host != null && one.host().matcher(host.toLowerCase(Locale.ROOT)).matches()
                || one.name().matcher(site).matches() || one.name().matcher(last).matches()).findFirst();
        if (portal.isEmpty()) {
            return usable(site);
        }
        var author = parts.length == 0 ? "" : parts[0].strip();
        var paper = usable(author.isEmpty() || portal(author) ? metas.getOrDefault("twitter:creator", "") : author);
        return paper.isEmpty() || portal(paper) ? portal.get().shown() : portal.get().shown() + ", " + paper;
    }

    /** What to say of a page nobody knows the name of: its portal's, else its host. */
    static String named(String host) {
        var plain = host.toLowerCase(Locale.ROOT);
        return PORTALS.stream().filter(one -> one.host().matcher(plain).matches()).map(Portal::shown).findFirst()
                .orElseGet(() -> plain.replaceFirst("^(?:www|m)\\.(?=[^.]+\\.)", ""));
    }

    private static boolean portal(String name) {
        return PORTALS.stream().anyMatch(one -> one.name().matcher(name).matches());
    }

    /** Neither an address or an account nor a sentence. */
    private static String usable(String name) {
        return name.startsWith("@") || name.contains("://") || name.length() > MAX_NAME ? "" : name;
    }

    /** The first value of each name. */
    static Map<String, String> metas(String html) {
        var found = new HashMap<String, String>();
        var page = html.substring(0, Math.min(html.length(), MAX_READ));
        var tag = META.matcher(page);
        // Each ">" is looked for once: a page of nothing but "<meta " would have every one of them read on to find its own.
        var close = -1;
        var read = -1;
        while (tag.find()) {
            if (tag.start() < read) {
                continue; // inside the tag before it
            }
            if (close < tag.end()) {
                close = page.indexOf('>', tag.end());
            }
            if (close < 0) {
                break;
            }
            if (close - tag.end() <= MAX_META) {
                readMeta(page.substring(tag.end(), close), found);
                read = close;
            }
        }
        return found;
    }

    private static void readMeta(String attributes, Map<String, String> found) {
        var name = NAME.matcher(attributes);
        var content = CONTENT.matcher(attributes);
        if (name.find() && content.find()) {
            var value = content.group(1) != null ? content.group(1) : content.group(2);
            found.putIfAbsent(name.group(1).toLowerCase(Locale.ROOT),
                    HtmlUtils.htmlUnescape(value).replaceAll("[\\s\\p{Cntrl}\\p{Z}]+", " ").strip());
        }
    }
}
