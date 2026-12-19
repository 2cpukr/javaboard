package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.member.MemberBioService;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.Optional;

/**
 * One post as read, with the posts before and after it in the board's list. The view count shown includes the
 * views not yet written to the database ({@link ArticleViews}).
 */
@Service
public class ArticleViewQuery {

    private final ArticleQueryService posts;
    private final ArticleSummaryRepository articles;
    private final ArticleBodyRenderer bodyRenderer;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final SkinFields skinFields;
    private final ArticleViews views;
    private final MemberBioService bios;
    private final EditedMark editedMark;

    public ArticleViewQuery(ArticleQueryService posts, ArticleSummaryRepository articles, ArticleBodyRenderer bodyRenderer,
                            MemberDisplayNames names, DisplayTime displayTime, SkinFields skinFields, ArticleViews views,
                            MemberBioService bios, EditedMark editedMark) {
        this.bios = bios;
        this.editedMark = editedMark;
        this.posts = posts;
        this.articles = articles;
        this.bodyRenderer = bodyRenderer;
        this.names = names;
        this.displayTime = displayTime;
        this.skinFields = skinFields;
        this.views = views;
    }

    @Transactional(readOnly = true)
    public ArticleView view(Board board, Long id, Long viewerId, BoardPermissions permissions) {
        return view(board, posts.find(board, id), viewerId, permissions);
    }

    /** The page of a post already read (by {@link ArticleReading#open}), so the post is not read again. */
    @Transactional(readOnly = true)
    public ArticleView view(Board board, Article article, Long viewerId, BoardPermissions permissions) {
        var limit = PageRequest.of(0, 1);
        // Others' questions on a 1:1 문의 board are never pointed to, not even as the previous or next post.
        boolean neighbours = !board.getListScope().ownOnly(permissions.manage());
        var previous = neighbours ? articles.findBefore(board, article.getThreadNo(), article.getReplyPath(), limit).stream().findFirst()
                : Optional.<ArticleSummary>empty();
        var next = neighbours ? articles.findAfter(board, article.getThreadNo(), article.getReplyPath(), limit).stream().findFirst()
                : Optional.<ArticleSummary>empty();
        var edited = editedMark.shows(article.getCreatedAt(), article.getUpdatedAt(), Instant.now());
        var author = ArticleQueryService.author(skinFields, board, article,
                names.authors(Collections.singleton(article.getAuthorId())));
        return new ArticleView(article.getId(), article.getTitle(), article.getContent(), bodyRenderer.html(board, article),
                author.name(), author.level(),
                displayTime.format(article.getCreatedAt()), edited ? displayTime.format(article.getUpdatedAt()) : null,
                (int) views.shown(article), article.getDepth(), article.isNotice(),
                article.isFirstPost(), viewerId != null && article.isWrittenBy(viewerId),
                ArticleQueryService.canReply(board, article, permissions),
                previous.map(ArticleViewQuery::neighbour).orElse(null), next.map(ArticleViewQuery::neighbour).orElse(null),
                article.isSecret(), skinFields.shown(board, article.getExtras()), author.key(),
                author.showsProfile(), bios.under(author, article.getAuthorId()), author.icon(), author.gone(),
                article.getNoticeScope(), displayTime.toInput(article.getNoticeStartsAt()),
                displayTime.toInput(article.getNoticeEndsAt()));
    }

    private static ArticleView.Neighbour neighbour(ArticleSummary article) {
        return new ArticleView.Neighbour(article.getId(), article.getTitle());
    }
}
