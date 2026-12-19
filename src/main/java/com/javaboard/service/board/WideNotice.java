package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.NoticeScope;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;

import java.time.Instant;

/**
 * A group or site-wide notice (그룹·전체 공지) as other boards list it ({@link GlobalNotices}).
 *
 * @param groupId  its board's group
 * @param startsAt when it starts to show ({@code null}: at once)
 * @param endsAt   when it stops ({@code null}: never)
 */
public record WideNotice(RecentArticle article, NoticeScope scope, Long groupId, Instant startsAt, Instant endsAt) {

    /** Shown now, between its start and its end. */
    public boolean showsAt(Instant now) {
        return (startsAt == null || !startsAt.isAfter(now)) && (endsAt == null || endsAt.isAfter(now));
    }

    /** Listed on that board (another board of its group, or any other board for a site-wide notice). */
    public boolean reaches(Board board) {
        return !article.boardId().equals(board.getId())
                && (scope == NoticeScope.SITE || groupId.equals(board.getGroup().getId()));
    }
}
