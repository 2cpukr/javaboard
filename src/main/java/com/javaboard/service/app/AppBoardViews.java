package com.javaboard.service.app;

import com.javaboard.dto.app.AppArticlePage;
import com.javaboard.dto.app.AppArticleView;
import com.javaboard.dto.attachment.PostAttachments;
import com.javaboard.dto.board.ArticleComments;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import com.javaboard.service.board.notice.GlobalNotices;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.message.BlockedMembers;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The app's board answers (list, post, comments) as the viewer sees them. For a member who blocked someone, by the same rule as the web pages ({@link BlockedMembers}):
 * the blocked member is named "차단한 회원" in lists, and their posts' text, attachments and poll and their comments'
 * text are replaced. The answers keep their shape; nothing changes for visitors or members who blocked nobody.
 */
@Component
public class AppBoardViews {

    private final AppArticleViewer viewer;
    private final BlockedMembers blockedMembers;
    private final GlobalNotices globalNotices;
    private final BoardSkins skins;

    public AppBoardViews(AppArticleViewer viewer, BlockedMembers blockedMembers, GlobalNotices globalNotices,
                         BoardSkins skins) {
        this.skins = skins;
        this.viewer = viewer;
        this.blockedMembers = blockedMembers;
        this.globalNotices = globalNotices;
    }

    /**
     * One page of a board's list as the viewer ({@code null} for a visitor) sees it, with the group and site-wide
     * notices the web list shows above it ({@link GlobalNotices}) and, for a picture skin, each post's picture at its
     * app address.
     */
    public AppArticlePage page(Board board, Authentication viewer, BoardPermissions permissions, boolean searching,
                               ArticleListView list, Long viewerId) {
        var pictures = skins.of(board.getSkin()).pictures(board, list, permissions).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, picture -> AppApi.PREFIX + picture.getValue()));
        var page = AppArticlePage.of(globalNotices.on(board, viewer, searching), list).withPictures(pictures);
        var blocked = blockedMembers.keysOf(viewerId);
        if (blocked.isEmpty()) {
            return page;
        }
        var wide = posts(page.globalNotices(), blocked);
        page.rows().stream().filter(row -> BlockedMembers.hides(blocked, row.authorKey())).forEach(row -> pictures.remove(row.id()));
        return new AppArticlePage(wide, rows(page.notices(), blocked), rows(page.top(), blocked), rows(page.rows(), blocked), page.total(), page.capped(), page.stoppedAt(), page.page(),
                page.totalPages(), page.badges(), pictures);
    }

    /** Posts of several boards (the app's home, 최근 게시글) as the viewer ({@code null} for a visitor) sees them. */
    public List<RecentArticle> posts(List<RecentArticle> posts, Long viewerId) {
        var blocked = blockedMembers.keysOf(viewerId);
        return blocked.isEmpty() ? posts : posts(posts, blocked);
    }

    /** One post as the viewer sees it ({@link AppArticleViewer#view}). */
    public AppArticleView view(Board board, Long id, Long viewerId, BoardPermissions permissions, String readerKey) {
        var view = viewer.view(board, id, viewerId, permissions, readerKey);
        var blocked = blockedMembers.keysOf(viewerId);
        if (blocked.isEmpty()) {
            return view;
        }
        var comments = comments(view.comments(), blocked);
        if (!BlockedMembers.hides(blocked, view.article().authorKey())) {
            return new AppArticleView(view.article(), view.permissions(), comments, view.attachments(), view.votes(),
                    view.scrapped(), view.poll(), view.giveaway(), view.skin(), view.postNotice(),
                    view.commentWait(), view.analyticsTitle(), view.own(), view.heldAd());
        }
        return new AppArticleView(view.article().blocked(BlockedMembers.NAME, BlockedMembers.POST), view.permissions(),
                comments, PostAttachments.NONE, view.votes(), view.scrapped(), null, null, view.skin(), view.postNotice(),
                    view.commentWait(), view.analyticsTitle(), view.own(), view.heldAd());
    }

    /** A page of a post's comments as the viewer sees it. */
    public ArticleComments comments(ArticleComments comments, Long viewerId) {
        var blocked = blockedMembers.keysOf(viewerId);
        return blocked.isEmpty() ? comments : comments(comments, blocked);
    }

    private static ArticleComments comments(ArticleComments comments, Set<String> blocked) {
        if (comments == null) {
            return null;
        }
        return new ArticleComments(comments.items().stream().map(comment -> BlockedMembers.hides(blocked, comment.authorKey())
                ? comment.blocked(BlockedMembers.NAME, BlockedMembers.COMMENT) : comment).toList(),
                comments.count(), comments.pages());
    }

    private static List<RecentArticle> posts(List<RecentArticle> posts, Set<String> blocked) {
        return posts.stream().map(post -> BlockedMembers.hides(blocked, post.article().authorKey())
                ? new RecentArticle(post.boardId(), post.boardCode(), post.boardName(), post.article().blocked(BlockedMembers.NAME))
                : post).toList();
    }

    private static List<ArticleRow> rows(List<ArticleRow> rows, Set<String> blocked) {
        return rows.stream().map(row -> BlockedMembers.hides(blocked, row.authorKey()) ? row.blocked(BlockedMembers.NAME) : row)
                .toList();
    }
}
