package com.javaboard.dto.board;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.web.util.HtmlUtils;

/**
 * What a link in a post leads to, shown under its address: where it is from and its title. An AI's short summary opens under
 * them (site-ui/link-box.js): it may be wrong or unwelcome, so nobody sees it unasked (user decision 2026-12-31).
 *
 * <p>Somebody's post on X or Threads has only whose it is as its source, and neither title nor summary, and a page the
 * administrator's prompt says not to summarise (politics...) or with hardly any text has its title but no summary (user
 * decisions 2027-01-01).
 *
 * @param address the link as the member wrote it; it stays above, so what the page calls itself can be checked against it
 * @param summary what an AI wrote of it; {@code null} for none (not to be summarised, or an administrator took it off): only source and title show
 * @param source  the newspaper, the blog...; {@code null} when the page does not say
 * @param more    the page is in another language: more in Korean follows the summary when it is opened
 * @param id      what its opening is counted by (site-ui/link-opens.js); the app is not told
 */
public record LinkBox(String address, String source, String title, String summary, boolean more, @JsonIgnore Long id) {

    /**
     * What a reader may take off.
     *
     * @param own        the reader's own post: a × takes all of it off that post
     * @param everywhere an administrator: "요약 지우기" beside an opened one takes it off every post with the link
     */
    public record Removal(boolean own, boolean everywhere) {
    }

    /** Only whose post it is. */
    public static LinkBox author(String address, String author, Long id) {
        return new LinkBox(address, author, null, null, false, id);
    }

    /** The form of the page that the × belongs to (fragments/post.html): a paragraph cannot hold a form. */
    static final String REMOVE_FORM = "link-remove";
    /** The form of the page that "요약 지우기" belongs to, likewise. */
    static final String REMOVE_EVERYWHERE_FORM = "link-summary-off";
    /** As fragments/board :: adminMark. */
    private static final String ADMIN_MARK = "<span class=\"admin-only-mark inline-flex h-4 w-4 shrink-0 items-center justify-center rounded-full bg-amber-100 text-amber-700\" title=\"관리자 전용\">"
            + "<svg aria-hidden=\"true\" class=\"h-3 w-3\" viewBox=\"0 0 24 24\" fill=\"currentColor\"><path fill-rule=\"evenodd\" d=\"M12.516 2.17a.75.75 0 0 0-1.032 0 11.209 11.209 0 0 1-7.877 3.08.75.75 0 0 0-.722.515A12.74 12.74 0 0 0 2.25 9.75c0 5.942 4.064 10.933 9.563 12.348a.749.749 0 0 0 .374 0c5.499-1.415 9.563-6.406 9.563-12.348 0-1.39-.223-2.73-.635-3.985a.75.75 0 0 0-.722-.516l-.143.001c-2.996 0-5.717-1.17-7.734-3.08Zm3.094 8.016a.75.75 0 1 0-1.22-.872l-3.236 4.53L9.53 12.22a.75.75 0 0 0-1.06 1.06l2.25 2.25a.75.75 0 0 0 1.14-.094l3.75-5.25Z\" clip-rule=\"evenodd\"/></svg></span>";
    private static final String NEW_TAB = "\" target=\"_blank\" rel=\"nofollow ugc noopener noreferrer\"";

    /**
     * The address and the summary under it as HTML, the same in text posts and web editor posts; every value is escaped.
     * The address leads there, "AI 요약" opens the summary, the rest is only read. Without a summary there is nothing to open.
     * All there is to press stands together right after the source (user decision 2027-01-01).
     */
    public String html(Removal removal) {
        boolean own = removal.own();
        return "<span class=\"link-box\"><a" + (id == null ? "" : " data-link=\"" + id + "\"") + " class=\"short-address text-indigo-700 underline hover:text-indigo-600\" title=\""
                + escape(address) + "\" href=\"" + escape(address) + NEW_TAB + ">" + escape(address) + "</a><span class=\"link-box-about\"><span class=\"link-box-head\"><span>"
                + (source == null ? "" : escape(source)) + "</span>" + (summary == null ? "" : open()) + (own ? remove() : "")
                + (summary != null && removal.everywhere() ? removeEverywhere() : "") + "</span>"
                + (title == null ? "" : "<span class=\"link-box-title\">" + escape(title) + "</span>")
                + (summary == null ? "" : "<span class=\"link-box-text\" hidden>" + escape(summary) + "</span>") + "</span></span>";
    }

    private String open() {
        return "<button type=\"button\" class=\"link-box-ai\" aria-expanded=\"false\" aria-label=\"AI 요약: " + escape(title) + "\""
                + (more ? " data-more-of=\"" + escape(address) + "\"" : "") + ">AI 요약</button>";
    }

    private String remove() {
        return "<button type=\"submit\" form=\"" + REMOVE_FORM + "\" name=\"address\" value=\"" + escape(address)
                + "\" class=\"link-box-remove\" title=\"요약 지우기\" aria-label=\"요약 지우기: " + escape(title == null ? source : title) + "\">×</button>";
    }

    private String removeEverywhere() {
        return "<span class=\"link-box-off\"><button type=\"submit\" form=\"" + REMOVE_EVERYWHERE_FORM + "\" name=\"address\" value=\"" + escape(address)
                + "\" aria-label=\"관리자 전용, 요약 지우기: " + escape(title) + "\">" + ADMIN_MARK + "요약 지우기</button></span>";
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
