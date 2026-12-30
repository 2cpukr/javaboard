package com.javaboard.dto.board;

import org.springframework.web.util.HtmlUtils;

/**
 * What a link in a post leads to, shown under its address: where it is from, its title and an AI's short summary.
 *
 * @param address the link as the member wrote it; it stays above, so what the page calls itself can be checked against it
 * @param source  the newspaper, the blog...; {@code null} when the page does not say
 * @param more    the page is in another language: "한국어로 자세히 보기" under the summary (site-ui/link-detail.js)
 */
public record LinkBox(String address, String source, String title, String summary, boolean more) {

    /** The form of the page that the × belongs to (fragments/post.html): a paragraph cannot hold a form. */
    static final String REMOVE_FORM = "link-remove";
    private static final String NEW_TAB = "\" target=\"_blank\" rel=\"nofollow ugc noopener noreferrer\"";

    /**
     * The address and the summary under it as HTML, the same in text posts and web editor posts; every value is escaped.
     * The address is pressed, the summary only read (user decision 2026-12-29). In the reader's own post a × beside "AI 요약" takes the summary off.
     */
    public String html(boolean own) {
        return "<span class=\"link-box" + (own ? " is-own" : "") + "\"><a class=\"short-address text-indigo-700 underline hover:text-indigo-600\" title=\""
                + escape(address) + "\" href=\"" + escape(address) + NEW_TAB + ">" + escape(address) + "</a><span class=\"link-box-about\"><span class=\"link-box-head\"><span>"
                + (source == null ? "" : escape(source)) + "</span><span class=\"link-box-ai\">AI 요약</span></span><span class=\"link-box-title\">"
                + escape(title) + "</span><span class=\"link-box-text\">" + escape(summary) + "</span>" + (more ? open() : "") + "</span>" + (own ? remove() : "") + "</span>";
    }

    private String open() {
        return "<button type=\"button\" class=\"link-box-more\" aria-expanded=\"false\" data-address=\"" + escape(address)
                + "\">한국어로 자세히 보기</button>";
    }

    private String remove() {
        return "<button type=\"submit\" form=\"" + REMOVE_FORM + "\" name=\"address\" value=\"" + escape(address)
                + "\" class=\"link-box-remove\" title=\"요약 지우기\" aria-label=\"요약 지우기: " + escape(title) + "\">×</button>";
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
