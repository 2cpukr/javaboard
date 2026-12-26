package com.javaboard.dto.search;

import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.common.TextSearch;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * A site search ({@code /search}): the words (trimmed, at most 50 characters, each must be found in a post's title,
 * content or comments), an optional board to narrow to and the order. An empty query means no search.
 */
public record SiteSearch(String query, Long board, Sort sort) {

    public enum Sort {
        RELEVANCE("정확도"), RECENT("최신");

        private final String label;

        Sort(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public SiteSearch {
        query = TextSearch.normalize(query);
        sort = sort == null ? Sort.RELEVANCE : sort;
    }

    public boolean active() {
        return !query.isEmpty();
    }

    public SearchWords words() {
        return SearchWords.ofPosts(query);
    }

    public Sort[] sorts() {
        return Sort.values();
    }

    /** The same search on another board ({@code null}: all of them), first page. */
    public SiteSearch onBoard(Long boardId) {
        return new SiteSearch(query, boardId, sort);
    }

    /** The same search in another order, first page. */
    public SiteSearch sortedBy(Sort other) {
        return new SiteSearch(query, board, other);
    }

    /** The query string of this search on a page, e.g. {@code ?q=...&board=3&sort=RECENT&page=2}. */
    public String link(int page) {
        var parts = new ArrayList<String>();
        parts.add("q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
        if (board != null) {
            parts.add("board=" + board);
        }
        if (sort != Sort.RELEVANCE) {
            parts.add("sort=" + sort.name());
        }
        if (page > 1) {
            parts.add("page=" + page);
        }
        return "?" + String.join("&", parts);
    }
}
