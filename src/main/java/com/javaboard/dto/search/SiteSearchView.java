package com.javaboard.dto.search;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.javaboard.dto.common.PageNavigation;

import java.util.List;

/**
 * A page of site search results: the readable boards that have results with their counts (tabs), the posts in the
 * chosen order and page links.
 *
 * @param total results on every readable board (the 전체 tab), counted up to the limit on each board
 * @param capped some board has more results than the limit ({@code total} is then a lower bound)
 * @param stoppedAt how many of the results the site lets be looked through when there are more, else 0
 */
public record SiteSearchView(SiteSearch search, long total, boolean capped, int stoppedAt, List<Tab> tabs,
                             List<Result> results, PageNavigation navigation) {

    /** "1234", or "500+" when there are more than shown. */
    public String totalLabel() {
        return capped ? total + "+" : String.valueOf(total);
    }

    /** The board narrowed to has more results than were counted. */
    public boolean boardCapped() {
        return tabs.stream().anyMatch(tab -> tab.boardId().equals(search.board()) && tab.capped());
    }

    /** A board with results: {@code count} of them, more when {@code capped}. */
    public record Tab(Long boardId, String name, long count, boolean capped) {

        public String label() {
            return capped ? count + "+" : String.valueOf(count);
        }
    }

    /**
     * @param inComments the words were found only in the post's comments
     * @param authorKey the author's public id, {@code null} when there is no member to point at
     * @param mine written by the member searching (their own name offers no "쪽지 보내기")
     * @param authorGone the author has withdrawn: the member menu says so
     * @param secret a secret post, for the lock on the web (not in the app's answer)
     */
    public record Result(Long id, String boardCode, String boardName, List<Highlight> title, List<Highlight> snippet,
                         String author, Integer authorLevel, String date, int comments, boolean inComments,
                         String authorKey, boolean mine, boolean authorGone, @JsonIgnore boolean secret) {
    }

    public static SiteSearchView empty(SiteSearch search) {
        return new SiteSearchView(search, 0, false, 0, List.of(), List.of(), PageNavigation.of(1, 0));
    }
}
