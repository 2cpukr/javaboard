package com.javaboard.dto.member;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.board.PostStateBadge;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.SearchField;
import com.javaboard.dto.common.TextSearch;
import io.swagger.v3.oas.annotations.media.Schema;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The member's own posts or comments ({@code /my/articles}, {@code /my/comments}) or the posts they scrapped
 * ({@code /my/scraps}) on the boards they may read: the
 * board shown ({@code null} for all), counts per board, on a board whose posts have states (중고장터) counts per state,
 * one page of rows and the page links.
 */
public record MyBoardActivity(Filter filter, long total, List<Tab> tabs, List<StateTab> states, List<Row> rows,
                              PageNavigation navigation) {

    public static final MyBoardActivity EMPTY = new MyBoardActivity(new Filter(null), 0, List.of(), List.of(), List.of(),
            PageNavigation.of(1, 0));

    /** The newest rows of each list, for the boxes of 마이페이지. */
    public record Newest(List<Row> articles, List<Row> comments, List<Row> scraps) {
    }

    /** One board and how many of the member's posts or comments are on it. */
    public record Tab(Long boardId, String name, long count) {

        /** The count as the board tabs show it ({@code fragments/board :: boardTabs}). */
        public String label() {
            return String.valueOf(count);
        }
    }

    /** One state of the chosen board's posts ({@code PostState}) and how many of the member's are in it. */
    public record StateTab(String key, String label, long count) {
    }

    /**
     * A post (no {@code commentId} or {@code text}) or a comment (its text, under the post's title); {@code comments}
     * and {@code views} are the post's, for posts. A scrap carries its {@code scrapId} and the time it was scrapped.
     * {@code secret} says a post is a secret one, for the lock on the web (not in the app's answer).
     * {@code state} is the state of a member's own post where its board has them, {@code relist} that it may be put up again.
     */
    public record Row(String boardCode, String boardName, Long articleId, Long commentId, String title, String text,
                      String date, int comments, int views, Long scrapId, @JsonIgnore boolean secret,
                      @Schema(description = "거래 상태(중고장터의 내 글): 말과 색(OPEN, PAUSED, OVER), 없으면 null") PostStateBadge state,
                      @Schema(description = "지금 다시 올릴 수 있는 끝난 글") boolean relist) {

        public Row(String boardCode, String boardName, Long articleId, Long commentId, String title, String text,
                   String date, int comments, int views, Long scrapId, boolean secret) {
            this(boardCode, boardName, articleId, commentId, title, text, date, comments, views, scrapId, secret, null, false);
        }

        /** This row with its post's state. */
        public Row marked(PostStateBadge badge, boolean relistable) {
            return new Row(boardCode, boardName, articleId, commentId, title, text, date, comments, views, scrapId, secret,
                    badge, relistable);
        }

        /** The post's address, at the comment for a comment. */
        public String path() {
            return commentId == null ? PostLinks.post(boardCode, articleId)
                    : PostLinks.comment(boardCode, articleId, commentId);
        }
    }

    /**
     * The board chosen ({@code null} for all), the state of its posts ({@code null} for all) and, for scraps, the title search ({@code query}, trimmed and cut like other
     * searches; empty for none), kept on the tabs, page links ({@code fragments/board :: pagination}) and after a delete.
     */
    public record Filter(Long board, String query, String state) implements TextSearch {

        public Filter {
            query = TextSearch.normalize(query);
        }

        public Filter(Long board) {
            this(board, null);
        }

        public Filter(Long board, String query) {
            this(board, query, null);
        }

        public Filter onBoard(Long boardId) {
            return new Filter(boardId, query);
        }

        /** The same board's posts in this state only ({@code null}: all). */
        public Filter inState(String key) {
            return new Filter(board, query, key);
        }

        /** Scraps are searched by title only. */
        @Override
        public SearchField field() {
            return ArticleSearch.Field.TITLE;
        }

        @Override
        public List<? extends SearchField> fields() {
            return List.of(field());
        }

        @Override
        public String link(int page) {
            var parts = new ArrayList<String>();
            if (board != null) {
                parts.add("board=" + board);
            }
            if (state != null) {
                parts.add("state=" + state);
            }
            if (active()) {
                parts.add("q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
            }
            if (page > 1) {
                parts.add("page=" + page);
            }
            return parts.isEmpty() ? "" : "?" + String.join("&", parts);
        }
    }
}
