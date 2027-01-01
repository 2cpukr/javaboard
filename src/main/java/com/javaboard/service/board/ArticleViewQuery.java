package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.CommentsClosed;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CategoryField;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;

/** One post as read. The view count shown includes the views not yet written to the database ({@link ArticleViews}). */
@Service
public class ArticleViewQuery {

    private final ArticleQueryService posts;
    private final ArticleBodyRenderer bodyRenderer;
    private final PostAuthors authors;
    private final DisplayTime displayTime;
    private final SkinFields skinFields;
    private final ArticleViews views;
    private final EditedMark editedMark;
    private final VisitorCache visitorCache;
    private final BoardCategories categories;
    private final PostLinks links;
    private final SecretReaders secretReaders;

    public ArticleViewQuery(ArticleQueryService posts, ArticleBodyRenderer bodyRenderer, PostAuthors authors,
                            DisplayTime displayTime, SkinFields skinFields, ArticleViews views,
                            EditedMark editedMark, VisitorCache visitorCache, BoardCategories categories, PostLinks links,
                            SecretReaders secretReaders) {
        this.secretReaders = secretReaders;
        this.links = links;
        this.categories = categories;
        this.authors = authors;
        this.visitorCache = visitorCache;
        this.editedMark = editedMark;
        this.posts = posts;
        this.bodyRenderer = bodyRenderer;
        this.displayTime = displayTime;
        this.skinFields = skinFields;
        this.views = views;
    }

    @Transactional(readOnly = true)
    public ArticleView view(Board board, Long id, Long viewerId, BoardPermissions permissions) {
        return view(board, posts.find(board, id), viewerId, permissions);
    }

    /**
     * The page of a post already read (by {@link ArticleReading#openPage}), so the post is not read again. What visitors
     * see is the same for all of them and kept a few seconds ({@link VisitorCache}).
     */
    @Transactional(readOnly = true)
    public ArticleView view(Board board, Article article, Long viewerId, BoardPermissions permissions) {
        if (keptForVisitors(viewerId, permissions)) {
            return visitorCache.get("post", () -> build(board, article, null, permissions), article.getId());
        }
        return build(board, article, viewerId, permissions);
    }

    /**
     * The page of a post opened by {@link ArticleReading#openPage}: visitors get the kept copy when there is one,
     * without reading the post's text; otherwise the opened post's text is read (once).
     */
    @Transactional(readOnly = true)
    public ArticleView view(Board board, ArticleReading.OpenedPost opened, Long viewerId, BoardPermissions permissions) {
        if (keptForVisitors(viewerId, permissions)) {
            return visitorCache.get("post", () -> build(board, opened.post().get(), null, permissions), opened.head().getId());
        }
        return build(board, opened.post().get(), viewerId, permissions);
    }

    /** Whether this viewer's page of a post is the one kept for visitors (not signed in, not a board manager). */
    static boolean keptForVisitors(Long viewerId, BoardPermissions permissions) {
        return viewerId == null && !permissions.manage();
    }

    private ArticleView build(Board board, Article article, Long viewerId, BoardPermissions permissions) {
        var edited = editedMark.shows(article.getCreatedAt(), article.getUpdatedAt(), Instant.now());
        var author = authors.of(board, article);
        boolean mine = viewerId != null && article.isWrittenBy(viewerId);
        return new ArticleView(article.getId(), article.getTitle(), article.getContent(), bodyRenderer.html(board, article),
                author.name(), author.level(),
                displayTime.formatOpen(article.getCreatedAt()), edited ? displayTime.formatOpen(article.getUpdatedAt()) : null,
                edited && sameMinute(article.getCreatedAt(), article.getUpdatedAt()),
                (int) views.shown(article), article.getDepth(), article.isNotice(),
                article.isFirstPost(), mine, ArticleQueryService.canReply(board, article, permissions),
                article.isSecret(), shownFields(board, article, mine), author.key(),
                author.showsProfile(), authors.signature(author, article), author.icon(), author.gone(),
                article.getNoticeScope(), displayTime.toInput(article.getNoticeStartsAt()),
                displayTime.toInput(article.getNoticeEndsAt()), article.getCommentsClosed(),
                CommentsClosed.changeable(board, article, viewerId, permissions.moderate()), links.of(board, article),
                secretReaders.confirmedAd(article));
    }

    private static boolean sameMinute(Instant one, Instant other) {
        return one.truncatedTo(ChronoUnit.MINUTES).equals(other.truncatedTo(ChronoUnit.MINUTES));
    }

    /** The values under the title: the category first, then the skin's (personal ones whole only to the author). */
    private List<SkinFields.Shown> shownFields(Board board, Article article, boolean mine) {
        return Stream.concat(categories.nameOf(board, article).map(name -> new SkinFields.Shown(CategoryField.LABEL, name)).stream(),
                skinFields.shown(board, article.getExtras(), mine).stream()).toList();
    }
}
