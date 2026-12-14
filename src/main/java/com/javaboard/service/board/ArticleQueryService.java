package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.board.ReplyPath;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.repository.board.ArticleTextMatch;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import com.javaboard.service.board.skin.SkinFields;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Reading boards: a page of the list (threads newest first, each reply under its parent), one post with its
 * neighbours, and the newest posts of several boards. Authors are named through {@link MemberDisplayNames} in one
 * query per page.
 */
@Service
public class ArticleQueryService {

    private static final Sort LIST_ORDER = Sort.by("threadNo", "replyPath");
    private static final Comparator<Article> NEWEST_FIRST = Comparator.comparing(Article::getCreatedAt)
            .thenComparing(Article::getId).reversed();

    private final ArticleRepository articles;
    private final ArticleBodyRenderer bodyRenderer;
    private final MemberDisplayNames names;
    private final CommentQueryService comments;
    private final DisplayTime displayTime;
    private final SkinFields skinFields;
    private final SecretReaders secretReaders;
    private final ArticleViews views;

    public ArticleQueryService(ArticleRepository articles, MemberDisplayNames names, CommentQueryService comments,
                               DisplayTime displayTime, ArticleBodyRenderer bodyRenderer, SkinFields skinFields,
                               SecretReaders secretReaders, ArticleViews views) {
        this.views = views;
        this.secretReaders = secretReaders;
        this.skinFields = skinFields;
        this.bodyRenderer = bodyRenderer;
        this.articles = articles;
        this.comments = comments;
        this.names = names;
        this.displayTime = displayTime;
    }

    /**
     * One page of the board. Without a search, notices are listed above the posts (on every page) and left out
     * of them; a search looks through every post, notices included, but not others' secret posts unless
     * {@code moderator}. On a board that lists only one's own posts (1:1 문의) members see only theirs besides
     * notices; moderators see all.
     */
    @Transactional(readOnly = true)
    public ArticleListView list(Board board, int page, ArticleSearch search, Long viewerId, boolean moderator) {
        var notices = search.active() ? List.<Article>of() : articles.findByBoardAndNoticeTrueOrderByThreadNoAscReplyPathAsc(board);
        Specification<Article> where = (root, query, cb) -> cb.equal(root.get("board"), board);
        var shared = board.getListScope() == ListScope.ALL ? List.of(board.getId()) : List.<Long>of();
        where = where.and(search.active() ? matching(board, search, viewerId, moderator)
                .and(ArticleTextMatch.visibleTo(viewerId, moderator, shared))
                : (root, query, cb) -> cb.isFalse(root.get("notice")));
        if (board.getListScope().ownOnly(moderator)) {
            where = where.and((root, query, cb) -> viewerId == null ? cb.disjunction()
                    : cb.equal(root.get("author").get("id"), viewerId));
        }
        var requested = Math.max(page, 1);
        Page<Article> result = articles.findAll(where, PageRequest.of(requested - 1, board.getPageRows(), LIST_ORDER));
        if (result.getContent().isEmpty() && requested > 1 && result.getTotalPages() > 0) {
            result = articles.findAll(where, PageRequest.of(result.getTotalPages() - 1, board.getPageRows(), LIST_ORDER));
        }
        var shown = new Shown(Stream.concat(notices.stream(), result.getContent().stream()).toList(), viewerId);
        long first = result.getTotalElements() - result.getPageable().getOffset();
        var rows = new ArrayList<ArticleRow>();
        for (int i = 0; i < result.getContent().size(); i++) {
            rows.add(row(result.getContent().get(i), first - i, shown, board.getNewMark()));
        }
        return new ArticleListView(notices.stream().map(article -> row(article, null, shown, board.getNewMark())).toList(), List.copyOf(rows),
                result.getTotalElements(), PageNavigation.of(result.getNumber() + 1, result.getTotalPages()), search);
    }

    /** The post with this id on this board; 404 when it is on another board or gone. */
    @Transactional(readOnly = true)
    public Article find(Board board, Long id) {
        return articles.findById(id).filter(article -> article.getBoard().getId().equals(board.getId()))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."));
    }

    /**
     * The post, when the viewer may see it: 403 for a secret post of someone else unless {@code moderator} (an
     * administrator or a board manager) or the board's skin shows it to them ({@link SecretReaders}) — for everything
     * done to a post, not only reading it.
     */
    @Transactional(readOnly = true)
    public Article findVisible(Board board, Long id, Long viewerId, boolean moderator) {
        var article = find(board, id);
        secretReaders.require(board, article, viewerId, moderator);
        return article;
    }

    @Transactional(readOnly = true)
    public ArticleView view(Board board, Long id, Long viewerId, BoardPermissions permissions) {
        var article = find(board, id);
        var limit = PageRequest.of(0, 1);
        // Others' questions on a 1:1 문의 board are never pointed to, not even as the previous or next post.
        boolean neighbours = !board.getListScope().ownOnly(permissions.manage());
        var previous = neighbours ? articles.findBefore(board, article.getThreadNo(), article.getReplyPath(), limit).stream().findFirst()
                : java.util.Optional.<Article>empty();
        var next = neighbours ? articles.findAfter(board, article.getThreadNo(), article.getReplyPath(), limit).stream().findFirst()
                : java.util.Optional.<Article>empty();
        var edited = Duration.between(article.getCreatedAt(), article.getUpdatedAt()).toSeconds() > 0;
        var author = author(board, article, names.authors(Collections.singleton(article.getAuthorId())));
        return new ArticleView(article.getId(), article.getTitle(), article.getContent(), bodyRenderer.html(board, article),
                author.name(), author.level(),
                displayTime.format(article.getCreatedAt()), edited ? displayTime.format(article.getUpdatedAt()) : null,
                (int) (article.getViewCount() + views.pending(article.getId())), article.getDepth(), article.isNotice(),
                article.isFirstPost(), viewerId != null && article.isWrittenBy(viewerId), canReply(board, article, permissions),
                previous.map(ArticleQueryService::neighbour).orElse(null), next.map(ArticleQueryService::neighbour).orElse(null),
                article.isSecret(), skinFields.shown(board, article.getExtras()), author.key());
    }

    /** The newest posts of the given boards, at most {@code limit}: each board's newest, merged. */
    @Transactional(readOnly = true)
    public List<RecentArticle> recent(List<Long> boardIds, int limit) {
        if (boardIds.isEmpty()) {
            return List.of();
        }
        var found = boardIds.stream().flatMap(id -> articles.findRecent(id, PageRequest.of(0, limit)).stream())
                .sorted(NEWEST_FIRST).limit(limit).toList();
        var shown = new Shown(found, null);
        return found.stream().map(article -> new RecentArticle(article.getBoard().getId(), article.getBoard().getCode(),
                article.getBoard().getName(), row(article, null, shown, article.getBoard().getNewMark()))).toList();
    }

    /**
     * The newest posts of each board, {@code limits} of them per board id, as one list of rows per board; the
     * authors' names and comment counts are read once for all of them.
     */
    @Transactional(readOnly = true)
    public Map<Long, List<ArticleRow>> recentPerBoard(Map<Long, Integer> limits) {
        var perBoard = new java.util.LinkedHashMap<Long, List<Article>>();
        limits.forEach((boardId, limit) -> perBoard.put(boardId,
                articles.findRecent(boardId, PageRequest.of(0, limit))));
        var shown = new Shown(perBoard.values().stream().flatMap(List::stream).toList(), null);
        var rows = new java.util.LinkedHashMap<Long, List<ArticleRow>>();
        perBoard.forEach((boardId, found) -> rows.put(boardId, found.stream()
                .map(article -> row(article, null, shown, article.getBoard().getNewMark())).toList()));
        return rows;
    }

    /** A post of {@link #recent} with its board. */
    public record RecentArticle(Long boardId, String boardCode, String boardName, ArticleRow article) {
    }

    /** Replies (답글) are for READ+REPLY on first posts and replies below the deepest level, never on 1:1 문의 boards. */
    public static boolean canReply(Board board, Article article, BoardPermissions permissions) {
        return permissions.reply() && !article.isNotice() && article.getDepth() < ReplyPath.MAX_DEPTH
                && board.getListScope() == ListScope.ALL;
    }

    private Specification<Article> matching(Board board, ArticleSearch search, Long viewerId, boolean moderator) {
        if (search.field() != ArticleSearch.Field.AUTHOR) {
            return ArticleTextMatch.of(search.field(), search.words(), viewerId, moderator, List.of(board.getId()));
        }
        return names.idOf(search.query())
                .<Specification<Article>>map(id -> (root, query, cb) -> cb.equal(root.get("author").get("id"), id))
                .orElse((root, query, cb) -> cb.disjunction());
    }

    /**
     * What the rows of one page need besides the posts: authors' names and comment counts, one query each, and who
     * is looking ({@code null}: nobody in particular), to mark their own posts.
     */
    private final class Shown {
        private final Map<Long, MemberDisplayNames.Author> authors;
        private final Map<Long, Integer> commentCounts;
        private final Instant now = Instant.now();
        private final Long viewerId;

        Shown(List<Article> posts, Long viewerId) {
            this.viewerId = viewerId;
            authors = names.authors(posts.stream().map(Article::getAuthorId).toList());
            commentCounts = comments.counts(posts);
        }
    }

    private ArticleRow row(Article article, Long number, Shown shown, NewMark newMark) {
        var author = author(article.getBoard(), article, shown.authors);
        return new ArticleRow(article.getId(), number, article.getTitle(), author.name(), author.level(), displayTime.formatShort(article.getCreatedAt()),
                article.getViewCount(), article.getDepth(), article.isNotice(),
                newMark.shows(article.getCreatedAt(), shown.now), shown.commentCounts.getOrDefault(article.getId(), 0),
                article.getRecommendCount(), article.getDisrecommendCount(), article.isSecret(),
                shown.viewerId != null && article.isWrittenBy(shown.viewerId), author.key());
    }

    /** The post's author by name and level; a visitor's post by the name its skin keeps. */
    private MemberDisplayNames.Author author(Board board, Article article, Map<Long, MemberDisplayNames.Author> authors) {
        var guest = skinFields.guestName(board, article);
        return guest != null ? MemberDisplayNames.Author.guest(guest)
                : MemberDisplayNames.Author.of(authors, article.getAuthorId());
    }

    private static ArticleView.Neighbour neighbour(Article article) {
        return new ArticleView.Neighbour(article.getId(), article.getTitle());
    }
}
