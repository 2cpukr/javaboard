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

import java.util.List;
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
    private final List<CoveredPosts> covers;
    private final ApplicationEventPublisher events;

    public ArticleReading(ArticleQueryService articles, ArticleSummaryRepository summaries, SecretReaders secretReaders,
                          List<CoveredPosts> covers, ApplicationEventPublisher events) {
        this.articles = articles;
        this.summaries = summaries;
        this.secretReaders = secretReaders;
        this.covers = covers;
        this.events = events;
    }

    /**
     * @param readerId the member, or {@code null} for a visitor
     */
    @Transactional
    public Article open(Board board, Long id, Long readerId, BoardPermissions permissions) {
        var article = read(board, id, readerId, permissions);
        opening(article, board, readerId, permissions, false);
        return article;
    }

    private Article read(Board board, Long id, Long readerId, BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        return articles.findVisible(board, id, readerId, permissions.moderate());
    }

    /** A post opened for its page: what was checked of it, and the whole post (read the first time it is asked for). */
    public record OpenedPost(ArticleHead head, Supplier<Article> post) {
    }

    /**
     * Opening a post's page. A visitor's page may come from the visitors' copy ({@link ArticleViewQuery}), so it is
     * opened without its text and the text is read only when that copy is missing; anyone else's page always shows the
     * text, so the whole post is read once. A post the page covers for this reader ({@link CoveredPosts}) costs nothing.
     */
    @Transactional
    public OpenedPost openPage(Board board, Long id, Long readerId, BoardPermissions permissions) {
        if (ArticleViewQuery.keptForVisitors(readerId, permissions)) {
            var head = openHead(board, id, readerId, permissions);  // a visitor: nothing is covered
            return new OpenedPost(head, SingletonSupplier.of(() -> articles.find(board, id)));
        }
        var post = read(board, id, readerId, permissions);
        opening(post, board, readerId, permissions, covered(readerId, post));
        return new OpenedPost(post, () -> post);
    }

    /**
     * Opening a post without reading its text: its page (the text comes from the visitors' copy or is read after,
     * {@link ArticleViewQuery}) or one of its files (a picture in it, an attachment). The same rules as {@link #open},
     * read from the post's summary.
     */
    @Transactional
    public ArticleHead openHead(Board board, Long id, Long readerId, BoardPermissions permissions) {
        var article = checkHead(board, id, readerId, permissions);
        opening(article, board, readerId, permissions, false);
        return article;
    }

    /**
     * A picture in one of the post's comments: the page shows it under a covered post too, so it costs as little as the
     * page ({@link #openPage}); the post's own files are not shown there and are opened as any ({@link #openHead}).
     */
    @Transactional
    public void openCommentPicture(Board board, Long id, Long readerId, BoardPermissions permissions) {
        var article = checkHead(board, id, readerId, permissions);
        opening(article, board, readerId, permissions, covered(readerId, article));
    }

    private boolean covered(Long readerId, ArticleHead post) {
        return covers.stream().anyMatch(cover -> cover.covers(readerId, post));
    }

    private void opening(ArticleHead post, Board board, Long readerId, BoardPermissions permissions, boolean covered) {
        boolean exempt = permissions.moderate() || post.isWrittenBy(readerId) || covered;
        events.publishEvent(new ArticleOpeningEvent(board.getId(), post.getId(), readerId, exempt));
    }

    /** The post's summary when the reader may open it, without opening it: nothing is charged ({@link OpeningCharge}). */
    @Transactional(readOnly = true)
    public ArticleHead checkHead(Board board, Long id, Long readerId, BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        var article = summaries.findOnBoard(board.getId(), id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."));
        secretReaders.require(board, article, readerId, permissions.moderate());
        return article;
    }
}
