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

    /**
     * Opening one of a post's files (a picture in it, an attachment): the same rules as {@link #open}, read from the
     * post's summary, so a file request never reads the post's text.
     */
    @Transactional
    public ArticleHead openFile(Board board, Long id, Long readerId, boolean staff, BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        var article = summaries.findOnBoard(board.getId(), id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."));
        boolean moderator = staff || permissions.manage();
        secretReaders.require(board, article, readerId, moderator);
        events.publishEvent(new ArticleOpeningEvent(board.getId(), id, readerId,
                moderator || article.isWrittenBy(readerId)));
        return article;
    }
}
