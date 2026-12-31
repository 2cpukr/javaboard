package com.javaboard.dto.board;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.web.util.HtmlUtils;

/**
 * What a link in a post leads to, shown under its address: where it is from and its title. An AI's short summary opens under
 * them (site-ui/link-box.js): it may be wrong or unwelcome, so nobody sees it unasked (user decision 2026-12-31).
 *
 * <p>Somebody's post on X or Threads has only whose it is as its source, and neither title nor summary, and a page the
 * administrator's prompt says not to summarise (politics...) has its title but no summary (user decisions 2027-01-01).
 *
 * @param address the link as the member wrote it; it stays above, so what the page calls itself can be checked against it
 * @param source  the newspaper, the blog...; {@code null} when the page does not say
 * @param more    the page is in another language: more in Korean follows the summary when it is opened
 * @param id      what its opening is counted by (site-ui/link-opens.js); the app is not told
 */
public record LinkBox(String address, String source, String title, String summary, boolean more, @JsonIgnore Long id) {

    /** Only whose post it is. */
    public static LinkBox author(String address, String author, Long id) {
        return new LinkBox(address, author, null, null, false, id);
    }

    /** The form of the page that the × belongs to (fragments/post.html): a paragraph cannot hold a form. */
    static final String REMOVE_FORM = "link-remove";
    private static final String NEW_TAB = "\" target=\"_blank\" rel=\"nofollow ugc noopener noreferrer\"";

    /**
     * The address and the summary under it as HTML, the same in text posts and web editor posts; every value is escaped.
     * The address leads there, "AI 요약" opens the summary, the rest is only read. In the reader's own post a × beside "AI 요약" takes the summary off.
     */
    public String html(boolean own) {
        return "<span class=\"link-box" + (own ? " is-own" : "") + "\"><a" + (id == null ? "" : " data-link=\"" + id + "\"") + " class=\"short-address text-indigo-700 underline hover:text-indigo-600\" title=\""
                + escape(address) + "\" href=\"" + escape(address) + NEW_TAB + ">" + escape(address) + "</a><span class=\"link-box-about\"><span class=\"link-box-head\"><span>"
                + (source == null ? "" : escape(source)) + "</span>" + (summary == null ? "" : open()) + "</span>"
                + (title == null ? "" : "<span class=\"link-box-title\">" + escape(title) + "</span>")
                + (summary == null ? "" : "<span class=\"link-box-text\" hidden>" + escape(summary) + "</span>") + "</span>" + (own ? remove() : "") + "</span>";
    }

    private String open() {
        return "<button type=\"button\" class=\"link-box-ai\" aria-expanded=\"false\" aria-label=\"AI 요약: " + escape(title) + "\""
                + (more ? " data-more-of=\"" + escape(address) + "\"" : "") + ">AI 요약</button>";
    }

    private String remove() {
        return "<button type=\"submit\" form=\"" + REMOVE_FORM + "\" name=\"address\" value=\"" + escape(address)
                + "\" class=\"link-box-remove\" title=\"요약 지우기\" aria-label=\"요약 지우기: " + escape(title == null ? source : title) + "\">×</button>";
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
