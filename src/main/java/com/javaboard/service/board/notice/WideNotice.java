package com.javaboard.service.board.notice;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.NoticeScope;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;

import java.time.Instant;
import java.util.Set;

/**
 * A group or site-wide notice (그룹·전체 공지) as other boards list it ({@link GlobalNotices}).
 *
 * @param groupId  its board's group
 * @param startsAt when it starts to show ({@code null}: at once)
 * @param endsAt   when it stops ({@code null}: never)
 * @param byId     who made it one
 * @param onlyOn   the boards it may reach ({@link ManagedBoards}), {@code null} for no limit
 */
public record WideNotice(RecentArticle article, NoticeScope scope, Long groupId, Instant startsAt, Instant endsAt,
                         Long byId, Set<Long> onlyOn) {

    /** Shown now, between its start and its end. */
    public boolean showsAt(Instant now) {
        return (startsAt == null || !startsAt.isAfter(now)) && (endsAt == null || endsAt.isAfter(now));
    }

    /** Listed on that board (another board of its group, or any other board it may reach for a site-wide notice). */
    public boolean reaches(Board board) {
        return !article.boardId().equals(board.getId()) && (onlyOn == null || onlyOn.contains(board.getId()))
                && (scope == NoticeScope.SITE || groupId.equals(board.getGroup().getId()));
    }

    /** The same notice limited to these boards ({@code null}: no limit). */
    public WideNotice limitedTo(Set<Long> boards) {
        return new WideNotice(article, scope, groupId, startsAt, endsAt, byId, boards);
    }
}
