package com.javaboard.dto.board;

import com.javaboard.dto.common.PageNavigation;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * A page of a board's list: the notices (first page, not searching), the posts, and page links.
 *
 * @param top posts a site shows above the others, marked "광고" ({@code TopPosts}; first page, not searching); also among {@code rows} in their place
 * @param capped a search with more results than were counted: {@code total} of them, and the page after the last goes on
 * @param stoppedAt how many results of a search the site lets be looked through when there are more, else 0
 * @param badges the skin's marks of these notices and posts, by post id ({@code BoardSkin.badges})
 * @param pictures the posts' pictures, by post id, on the copy every visitor sees ({@code BoardSkin.forVisitors});
 *                 {@code null} when not read with the list. Shown only to those who may read the posts
 */
public record ArticleListView(List<ArticleRow> notices, List<ArticleRow> top, List<ArticleRow> rows, long total, boolean capped, int stoppedAt,
                              PageNavigation navigation, ArticleSearch search, Map<Long, RowBadge> badges,
                              Map<Long, String> pictures) {

    /** This page with the search's own count. */
    public ArticleListView counted(long total, boolean capped, int stoppedAt) {
        return new ArticleListView(notices, top, rows, total, capped, stoppedAt, navigation, search, badges, pictures);
    }

    /** This page with its posts' pictures. */
    public ArticleListView withPictures(Map<Long, String> pictures) {
        return new ArticleListView(notices, top, rows, total, capped, stoppedAt, navigation, search, badges, pictures);
    }

    /** "1234", or "500+" when there are more than counted. */
    public String totalLabel() {
        return capped ? total + "+" : String.valueOf(total);
    }

    /** The ids of the notices and posts on this page, each once. */
    public List<Long> ids() {
        return Stream.of(notices, top, rows).flatMap(List::stream).map(ArticleRow::id).distinct().toList();
    }
}
