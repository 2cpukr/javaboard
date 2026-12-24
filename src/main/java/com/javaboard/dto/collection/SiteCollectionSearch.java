package com.javaboard.dto.collection;

import com.javaboard.dto.common.TextSearch;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * What a site collection's manager looks for: words of the title, a nickname or a post's address, on one board or all,
 * within a time and in an order.
 *
 * @param board the board's code, {@code null} for all
 */
public record SiteCollectionSearch(String q, String board, Order order, Period period) {

    public enum Order {
        RECOMMENDED("추천 많은 순", "recommendCount"), VIEWED("조회 많은 순", "viewCount"), NEWEST("최신 순", "createdAt");

        private final String label;
        private final String property;

        Order(String label, String property) {
            this.label = label;
            this.property = property;
        }

        public String label() { return label; }
        public String property() { return property; }
    }

    public enum Period {
        MONTH("최근 1개월", 30), QUARTER("최근 3개월", 91), YEAR("최근 1년", 365), ALL("전체 기간", 0);

        private final String label;
        private final int days;

        Period(String label, int days) {
            this.label = label;
            this.days = days;
        }

        public String label() { return label; }
        /** How many days back, 0 for no limit. */
        public int days() { return days; }
    }

    public SiteCollectionSearch {
        // Longer than a search of words: a post's address may be pasted.
        q = q == null ? "" : q.strip();
        q = q.length() > 300 ? q.substring(0, 300) : q;
        board = board == null || board.isBlank() ? null : board;
        order = order == null ? Order.RECOMMENDED : order;
        period = period == null ? Period.QUARTER : period;
    }

    /** The words to look for in titles. */
    public String words() {
        return TextSearch.normalize(q);
    }

    /** What the list's address takes to show this page of the search (fragments/board :: pagination). */
    public String link(int page) {
        return at("") + (page > 1 ? "&page=" + page : "");
    }

    /** The list's address with this search, for the page links and to come back to. */
    public String at(String path) {
        var url = UriComponentsBuilder.fromPath(path).queryParam("order", order).queryParam("period", period);
        if (!q.isEmpty()) {
            url.queryParam("q", "{q}");
        }
        if (board != null) {
            url.queryParam("board", "{board}");
        }
        return url.encode().buildAndExpand(Map.of("q", q, "board", board == null ? "" : board)).toUriString();
    }
}
