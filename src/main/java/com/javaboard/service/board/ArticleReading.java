package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleSummaryRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.function.SingletonSupplier;

import java.util.function.Supplier;

/**
 * Opening a post that the reader may READ: its page and its files go through here, so what other modules require
 * for reading ({@link ArticleOpeningEvent}, e.g. points) holds for both.
 */
@Service
public class ArticleReading {

    private final ArticleQueryService articles;
    private final ArticleSummaryRepository summaries;
    private final SecretReaders secretReaders;
    private final ApplicationEventPublisher events;

    public ArticleReading(ArticleQueryService articles, ArticleSummaryRepository summaries, SecretReaders secretReaders,
                          ApplicationEventPublisher events) {
        this.articles = articles;
        this.summaries = summaries;
        this.secretReaders = secretReaders;
        this.events = events;
    }

    /**
     * @param readerId the member, or {@code null} for a visitor
     * @param staff    whether the reader is an administrator
     */
    @Transactional
    public Article open(Board board, Long id, Long readerId, boolean staff, BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        var article = articles.findVisible(board, id, readerId, staff || permissions.manage());
        boolean exempt = staff || permissions.manage() || (readerId != null && article.isWrittenBy(readerId));
        events.publishEvent(new ArticleOpeningEvent(board.getId(), id, readerId, exempt));
        return article;
    }

    /** A post opened for its page: what was checked of it, and the whole post (read the first time it is asked for). */
    public record OpenedPost(ArticleHead head, Supplier<Article> post) {
    }

    /**
     * Opening a post's page. A visitor's page may come from the visitors' copy ({@link ArticleViewQuery}), so it is
     * opened without its text and the text is read only when that copy is missing; anyone else's page always shows the
     * text, so the whole post is read once.
     */
    @Transactional
    public OpenedPost openPage(Board board, Long id, Long readerId, boolean staff, BoardPermissions permissions) {
        if (ArticleViewQuery.keptForVisitors(readerId, permissions)) {
            var head = openHead(board, id, readerId, staff, permissions);
            return new OpenedPost(head, SingletonSupplier.of(() -> articles.find(board, id)));
        }
        var post = open(board, id, readerId, staff, permissions);
        return new OpenedPost(post, () -> post);
    }

    /**
     * Opening a post without reading its text: its page (the text comes from the visitors' copy or is read after,
     * {@link ArticleViewQuery}) or one of its files (a picture in it, an attachment). The same rules as {@link #open},
     * read from the post's summary.
     */
    @Transactional
    public ArticleHead openHead(Board board, Long id, Long readerId, boolean staff, BoardPermissions permissions) {
        var article = checkHead(board, id, readerId, staff, permissions);
        events.publishEvent(new ArticleOpeningEvent(board.getId(), id, readerId,
                staff || permissions.manage() || article.isWrittenBy(readerId)));
        return article;
    }

    /** The post's summary when the reader may open it, without opening it: nothing is charged ({@link OpeningCharge}). */
    @Transactional(readOnly = true)
    public ArticleHead checkHead(Board board, Long id, Long readerId, boolean staff, BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        var article = summaries.findOnBoard(board.getId(), id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."));
        secretReaders.require(board, article, readerId, staff || permissions.manage());
        return article;
    }
}
