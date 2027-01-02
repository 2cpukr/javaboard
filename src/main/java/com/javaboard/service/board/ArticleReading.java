package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.repository.board.ArticleSummaryRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.function.SingletonSupplier;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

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
    private final List<OpeningCharge> charges;
    private final ApplicationEventPublisher events;
    private final VisitorCache visitorCache;

    public ArticleReading(ArticleQueryService articles, ArticleSummaryRepository summaries, SecretReaders secretReaders,
                          List<CoveredPosts> covers, List<OpeningCharge> charges, ApplicationEventPublisher events,
                          VisitorCache visitorCache) {
        this.articles = articles;
        this.summaries = summaries;
        this.secretReaders = secretReaders;
        this.covers = covers;
        this.charges = charges;
        this.events = events;
        this.visitorCache = visitorCache;
    }

    /** A post opened for an AI app: covered for its reader (its text is not to be shown), or not. */
    public record FreePost(Article post, boolean covered) {
    }

    /**
     * Opening a post for an AI app, which cannot ask its reader about paying: a post that would take points now is not
     * opened ({@link PostPriceException}).
     *
     * @param readerId the member, or {@code null} for a visitor
     * @param check    what else the caller requires of the post, run before it is opened: a post it refuses by
     *                 throwing changes nothing for the reader
     */
    @Transactional
    public FreePost openFree(Board board, Long id, Long readerId, BoardPermissions permissions, Consumer<Article> check) {
        var article = read(board, id, readerId, permissions);
        check.accept(article);
        boolean covered = covered(readerId, article);
        long price = exempt(article, readerId, permissions, covered) ? 0 : price(board, id, readerId);
        if (price > 0) {
            throw new PostPriceException(price);
        }
        opening(article, board, readerId, permissions, covered);
        return new FreePost(article, covered);
    }

    /**
     * Whether the reader sees the text of a post they were already let to ({@link ArticleQueryService#findVisible}) as
     * things are, without opening it: they may READ the board, the post is not covered for them, and opening it would
     * take no points.
     */
    @Transactional(readOnly = true)
    public boolean showsText(Board board, ArticleHead post, Long readerId, BoardPermissions permissions) {
        return permissions.read() && !covered(readerId, post)
                && (exempt(post, readerId, permissions, false) || price(board, post.getId(), readerId) <= 0);
    }

    /**
     * Like {@link #showsText}, whatever opening it would take: for the start of a post's text where members choose what to
     * open (모음, user decision 2027-01-02).
     */
    public boolean showsOpening(ArticleHead post, Long readerId, BoardPermissions permissions) {
        return permissions.read() && !covered(readerId, post);
    }

    /**
     * Which of these posts of the board {@link #showsText} shows the reader, secret ones and those closed to others aside,
     * whoever asks: for reading several at once on their behalf without opening any.
     */
    @Transactional(readOnly = true)
    public Set<Long> shown(Board board, Collection<Long> ids, Long readerId, BoardPermissions permissions) {
        return ids.isEmpty() ? Set.of() : summaries.findOnBoard(board.getId(), ids).stream()
                .filter(post -> !post.isSecret() && secretReaders.sees(board, post, readerId, false)
                        && showsText(board, post, readerId, permissions)).map(ArticleHead::getId).collect(Collectors.toSet());
    }

    /** The boards whose posts a visitor who may READ them still has to sign in for, because opening one takes points. */
    @Transactional(readOnly = true)
    public Set<Long> closedToVisitors() {
        return charges.stream().flatMap(charge -> charge.closedToVisitors().stream()).collect(Collectors.toSet());
    }

    private long price(Board board, Long id, Long readerId) {
        return charges.stream().mapToLong(charge -> charge.price(board.getId(), id, readerId)).sum();
    }

    private static void requireRead(BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
    }

    private Article read(Board board, Long id, Long readerId, BoardPermissions permissions) {
        requireRead(permissions);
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
            requireRead(permissions);
            // A visitor: nothing is covered, and what one may open every visitor may.
            var head = visitorCache.whenBusy("opened", () -> openHead(board, id, readerId, permissions), board.getId(), id);
            return new OpenedPost(head, SingletonSupplier.of(() -> articles.find(board, id)));
        }
        var post = read(board, id, readerId, permissions);
        opening(post, board, readerId, permissions, covered(readerId, post));
        return new OpenedPost(post, () -> post);
    }

    /**
     * Opening a post without reading its text: its page (the text comes from the visitors' copy or is read after,
     * {@link ArticleViewQuery}) or one of its files (a picture in it, an attachment). The same rules as
     * {@link #openPage}, read from the post's summary.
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
        events.publishEvent(new ArticleOpeningEvent(board.getId(), post.getId(), readerId,
                exempt(post, readerId, permissions, covered)));
    }

    private static boolean exempt(ArticleHead post, Long readerId, BoardPermissions permissions, boolean covered) {
        return permissions.moderate() || post.isWrittenBy(readerId) || covered;
    }

    /** The post's summary when the reader may open it, without opening it: nothing is charged ({@link OpeningCharge}). */
    @Transactional(readOnly = true)
    public ArticleHead checkHead(Board board, Long id, Long readerId, BoardPermissions permissions) {
        requireRead(permissions);
        var article = summaries.findOnBoard(board.getId(), id)
                .orElseThrow(ArticleQueryService::notFound);
        secretReaders.require(board, article, readerId, permissions.moderate());
        return article;
    }
}
