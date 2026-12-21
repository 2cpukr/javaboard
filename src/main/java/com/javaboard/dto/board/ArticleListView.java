package com.javaboard.dto.board;

import com.javaboard.dto.common.PageNavigation;

import java.util.List;
import java.util.stream.Stream;

/** A page of a board's list: the notices (first page, not searching), the posts, and page links. */
public record ArticleListView(List<ArticleRow> notices, List<ArticleRow> rows, long total, PageNavigation navigation,
                              ArticleSearch search) {

    /** The ids of the notices and posts on this page. */
    public List<Long> ids() {
        return Stream.concat(notices.stream(), rows.stream()).map(ArticleRow::id).toList();
    }
}
