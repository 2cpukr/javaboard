package com.javaboard.service.board;

import com.javaboard.service.board.notice.WideNotice;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.board.ReplyPath;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.exception.BusinessException;
import com.javaboard.exception.PostNotFoundException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import com.javaboard.service.board.skin.SkinFields;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Reading boards: a page of the list (threads newest first, each reply under its parent), finding one post
 * ({@link ArticleViewQuery} shows it), and the newest posts of several boards. Authors are named through {@link MemberDisplayNames} in one
 * query per page.
 */
@Service
public class ArticleQueryService {

    private static final Sort LIST_ORDER = Sort.by("threadNo", "replyPath");

    private final ArticleRepository articles;
    private final ArticleSummaryRepository summaries;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final SkinFields skinFields;
    private final SecretReaders secretReaders;
    private final BoardListPages listPages;
    private final BoardSearchPages searchPages;
    private final VisitorCache visitorCache;

    public ArticleQueryService(ArticleRepository articles, ArticleSummaryRepository summaries, MemberDisplayNames names,
                               DisplayTime displayTime, SkinFields skinFields, SecretReaders secretReaders,
                               BoardListPages listPages, BoardSearchPages searchPages, VisitorCache visitorCache) {
        this.searchPages = searchPages;
        this.listPages = listPages;
        this.visitorCache = visitorCache;
        this.secretReaders = secretReaders;
        this.skinFields = skinFields;
        this.articles = articles;
        this.summaries = summaries;
        this.names = names;
        this.displayTime = displayTime;
    }

    /**
     * One page of the board. Without a search, notices are listed above the posts of the first page (not of the next
     * ones) and also stay among the posts where they were written, so that a post made a notice does not vanish from its
     * place (user decision 2026-12-26); a search looks through every post, notices included, but not others' secret
     * posts unless {@code moderator}. On a board that lists only one's own posts (1:1 문의) members see only theirs
     * besides notices; moderators see all. Narrowed to posts with a picture it has no notices above. A search is
     * {@link #searched}, best called there. Below the notices stand the posts a site shows first ({@link TopPosts}).
     */
    @Transactional(readOnly = true)
    public ArticleListView list(Board board, int page, ArticleSearch search, Long viewerId, boolean moderator) {
        if (search.active()) {
            return searched(board, page, search, viewerId, moderator);
        }
        if (viewerId == null && !moderator) {
            // The same for every visitor: kept a few seconds (VisitorCache).
            return visitorCache.get("list", () -> skinFields.forVisitors(board, read(board, page, search, null, false, false)), board.getId(), page,
                    String.valueOf(search.category()), search.photos(), String.valueOf(search.stateKey()), search.general());
        }
        return read(board, page, search, viewerId, moderator, false);
    }

    /**
     * {@link #list} for the administrators' notice screen (공지): the notices stand above every page, so a post made a
     * notice stays in sight wherever the administrator is.
     */
    @Transactional(readOnly = true)
    public ArticleListView listWithNotices(Board board, int page, ArticleSearch search, boolean moderator) {
        return search.active() ? searched(board, page, search, null, moderator)
                : read(board, page, search, null, moderator, true);
    }

    /**
     * One page of what a search finds on the board ({@link BoardSearchPages}). Not in a transaction: a search may wait
     * for its turn ({@code SearchRuns}), which must not hold a database connection meanwhile.
     */
    public ArticleListView searched(Board board, int page, ArticleSearch search, Long viewerId, boolean moderator) {
        var found = searchPages.page(board, search, viewerId, moderator, page);
        // Numbered down from the last post counted; with more than that, from the end of the last page.
        long numbered = found.capped() || found.stoppedAt() > 0 ? (long) found.pages() * board.getPageRows() : found.total();
        var result = new PageImpl<>(found.posts(), PageRequest.of(found.page() - 1, board.getPageRows()), numbered);
        return view(board, List.of(), List.of(), result, viewerId, search).counted(found.total(), found.capped(), found.stoppedAt());
    }

    private ArticleListView read(Board board, int page, ArticleSearch search, Long viewerId, boolean moderator,
                                 boolean noticesOnEveryPage) {
        Specification<Article> where = (root, query, cb) -> cb.equal(root.get("board"), board);
        if (board.getListScope().ownOnly(moderator)) {
            where = where.and((root, query, cb) -> viewerId == null ? cb.disjunction()
                    : cb.equal(root.get("author").get("id"), viewerId));
        }
        where = where.and(search.narrowing());
        var requested = PageNavigation.index(page) + 1;
        Page<ArticleSummary> result = page(board, where, search, viewerId, moderator, requested - 1);
        if (result.getContent().isEmpty() && requested > 1 && result.getTotalPages() > 0) {
            result = page(board, where, search, viewerId, moderator, result.getTotalPages() - 1);
        }
        boolean noticesHere = noticesOnEveryPage || result.getNumber() == 0 || result.getTotalPages() == 0;
        var notices = noticesHere && search.withNotices() ? summaries.findByBoardAndNoticeTrueOrderByThreadNoAscReplyPathAsc(board)
                : List.<ArticleSummary>of();
        var top = noticesHere && !noticesOnEveryPage && search.withNotices() && board.getListScope() == ListScope.ALL
                ? listPages.top(board) : List.<ArticleSummary>of();
        return view(board, notices, top, result, viewerId, search);
    }

    /** A page of the board's posts found by another list (e.g. a skin's own), as list rows numbered like the board's. */
    @Transactional(readOnly = true)
    public ArticleListView view(Board board, Page<ArticleSummary> result, Long viewerId) {
        return view(board, List.of(), List.of(), result, viewerId, ArticleSearch.NONE);
    }

    private ArticleListView view(Board board, List<ArticleSummary> notices, List<ArticleSummary> top, Page<ArticleSummary> result,
                                 Long viewerId, ArticleSearch search) {
        var posts = Stream.of(notices, top, result.getContent()).flatMap(List::stream).toList();
        var shown = new Shown(posts, viewerId);
        long first = result.getTotalElements() - result.getPageable().getOffset();
        var rows = new ArrayList<ArticleRow>();
        for (int i = 0; i < result.getContent().size(); i++) {
            rows.add(row(result.getContent().get(i), first - i, shown, board.getNewMark()));
        }
        return new ArticleListView(notices.stream().map(article -> row(article, null, shown, board.getNewMark())).toList(),
                top.stream().map(article -> row(article, null, shown, board.getNewMark())).toList(), List.copyOf(rows),
                result.getTotalElements(), false, 0, PageNavigation.of(result.getNumber() + 1, result.getTotalPages()), search,
                skinFields.badges(board, posts), null);
    }

    /** The post with this id on this board; 404 when it is on another board or gone. */
    @Transactional(readOnly = true)
    public Article find(Board board, Long id) {
        return articles.findOnBoard(board.getId(), id).orElseThrow(ArticleQueryService::notFound);
    }

    /**
     * {@link #find}, locked until the transaction ends: a change to the whole post (an edit) waits for one made at the
     * same moment (an answer chosen, a trade closed, a vote or view counted) and then reads it, instead of writing its
     * older values back over it. Call it before anything else in the transaction reads the post.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Article lock(Board board, Long id) {
        return articles.lockOnBoard(board.getId(), id).orElseThrow(ArticleQueryService::notFound);
    }

    /** 404 "글을 찾을 수 없습니다.". */
    public static BusinessException notFound() {
        return new PostNotFoundException();
    }

    /**
     * The post's summary, without its text, for what needs only whether it is there, its author, title or counts
     * (AGENTS "쿼리는 적게, 쓰는 칸만"); 404 like {@link #find}.
     */
    @Transactional(readOnly = true)
    public ArticleSummary head(Board board, Long id) {
        return summaries.findOnBoard(board.getId(), id)
                .orElseThrow(ArticleQueryService::notFound);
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

    /** The title of a post the viewer may see (else refused as {@link #findVisible}), without its text. */
    @Transactional(readOnly = true)
    public String visibleTitle(Board board, Long id, Long viewerId, boolean moderator) {
        var article = head(board, id);
        secretReaders.require(board, article, viewerId, moderator);
        return article.getTitle();
    }

    /**
     * The newest posts of each board, {@code limits} of them per board id (one query per board, so PostgreSQL reads
     * its partition's newest index entries), with when each was written so boards can be merged in the list's order
     * ({@link RecentPost#NEWEST_FIRST}); the authors' names are read once for all of them. Made without a viewer.
     */
    @Transactional(readOnly = true)
    public Map<Long, List<RecentPost>> newestPerBoard(Map<Long, Integer> limits) {
        var perBoard = new java.util.LinkedHashMap<Long, List<ArticleSummary>>();
        limits.forEach((boardId, limit) -> perBoard.put(boardId,
                summaries.findRecent(boardId, PageRequest.of(0, limit))));
        var shown = new Shown(perBoard.values().stream().flatMap(List::stream).toList(), null);
        var posts = new java.util.LinkedHashMap<Long, List<RecentPost>>();
        perBoard.forEach((boardId, found) -> posts.put(boardId, found.stream()
                .map(article -> new RecentPost(article.getCreatedAt(), withBoard(article, shown))).toList()));
        return posts;
    }

    /** These posts of one board or several as the home page keeps them, made without a viewer like {@link #newestPerBoard}. */
    public List<RecentPost> recentPosts(List<ArticleSummary> found) {
        var shown = new Shown(found, null);
        return found.stream().map(article -> new RecentPost(article.getCreatedAt(), withBoard(article, shown))).toList();
    }

    /** The group and site-wide notices (any period), newest first, made without a viewer (for {@link GlobalNotices}). */
    @Transactional(readOnly = true)
    public List<WideNotice> wideNotices() {
        var found = summaries.findWideNotices();
        var rows = withBoards(found);
        var notices = new ArrayList<WideNotice>();
        for (int i = 0; i < found.size(); i++) {
            var article = found.get(i);
            notices.add(new WideNotice(rows.get(i), article.getNoticeScope(), article.getBoard().getGroup().getId(),
                    article.getNoticeStartsAt(), article.getNoticeEndsAt(), article.getNoticeById(), null));
        }
        return List.copyOf(notices);
    }

    /** Rows with their boards, made without a viewer (also for other modules' lists over several boards). */
    public List<RecentArticle> withBoards(List<ArticleSummary> found) {
        var shown = new Shown(found, null);
        return found.stream().map(article -> withBoard(article, shown)).toList();
    }

    private RecentArticle withBoard(ArticleSummary article, Shown shown) {
        return new RecentArticle(article.getBoard().getId(), article.getBoard().getCode(), article.getBoard().getName(),
                row(article, null, shown, article.getBoard().getNewMark()));
    }

    /** A post with its board, for lists over several boards (the home page's newest posts, wide notices). */
    public record RecentArticle(Long boardId, String boardCode, String boardName, ArticleRow article) {

        /** This post as its author sees it. */
        RecentArticle own() {
            return new RecentArticle(boardId, boardCode, boardName, article.own());
        }
    }

    /** A post of {@link #newestPerBoard} with when it was written (the row's date is only for showing). */
    public record RecentPost(Instant createdAt, RecentArticle post) {

        /** The list's order over several boards: newest first, then the higher id. */
        public static final Comparator<RecentPost> NEWEST_FIRST = Comparator.comparing(RecentPost::createdAt)
                .thenComparing(post -> post.post().article().id()).reversed();
    }

    /** Replies (답글) are for READ+REPLY on first posts and replies below the deepest level, never on 1:1 문의 boards. */
    public static boolean canReply(Board board, Article article, BoardPermissions permissions) {
        return permissions.reply() && !article.isNotice() && article.getDepth() < ReplyPath.MAX_DEPTH
                && board.getListScope() == ListScope.ALL;
    }

    /**
     * A page of the list. The plain list (everyone's posts) takes its total from {@link BoardPostCounts} instead of
     * counting the board on every page.
     */
    private Page<ArticleSummary> page(Board board, Specification<Article> where, ArticleSearch search,
                                      Long viewerId, boolean moderator, int index) {
        var pageable = PageRequest.of(index, board.getPageRows(), LIST_ORDER);
        if (board.getListScope().ownOnly(moderator)) {
            return listPages.matching(board, where, pageable);
        }
        if (search.filtered()) {
            return listPages.filtered(board, search, viewerId, moderator, pageable);
        }
        return search.category() != null ? listPages.category(board, search.category(), pageable)
                : listPages.page(board, pageable);
    }

    /**
     * What the rows of one page need besides the posts: authors' names (one query; comment counts are kept on the posts), and who
     * is looking ({@code null}: nobody in particular), to mark their own posts, and which are confirmed advertisements (asked
     * only when one is secret).
     */
    private final class Shown {
        private final Map<Long, MemberDisplayNames.Author> authors;
        private final Instant now = Instant.now();
        private final Long viewerId;
        private final Set<Long> confirmedAds;

        Shown(List<? extends ArticleHead> posts, Long viewerId) {
            this.viewerId = viewerId;
            authors = names.authors(posts.stream().map(ArticleHead::getAuthorId).toList());
            confirmedAds = secretReaders.confirmedAds(posts);
        }
    }

    private ArticleRow row(ArticleHead article, Long number, Shown shown, NewMark newMark) {
        var author = author(skinFields, article.getBoard(), article, shown.authors);
        return new ArticleRow(article.getId(), number, article.getTitle(), author.name(), author.level(), displayTime.formatShort(article.getCreatedAt()),
                article.getViewCount(), article.getDepth(), article.isNotice(),
                newMark.shows(article.getCreatedAt(), shown.now), article.getCommentCount(),
                article.getRecommendCount(), article.getDisrecommendCount(), article.isSecret(),
                shown.viewerId != null && article.isWrittenBy(shown.viewerId), author.key(), author.icon(),
                author.gone(), article.getCategoryId(), shown.confirmedAds.contains(article.getId()));
    }

    /** The post's author by name and level; a visitor's post by the name its skin keeps. */
    public static MemberDisplayNames.Author author(SkinFields skinFields, Board board, ArticleHead article,
                                                   Map<Long, MemberDisplayNames.Author> authors) {
        var guest = skinFields.guestName(board, article);
        return guest != null ? MemberDisplayNames.Author.guest(guest)
                : MemberDisplayNames.Author.of(authors, article.getAuthorId());
    }
}
