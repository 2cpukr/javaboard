package com.javaboard.service.board.comment;

import com.javaboard.service.board.EditedMark;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.dto.board.ArticleComments;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CommentPhoto;
import com.javaboard.dto.board.CommentView;
import com.javaboard.dto.board.VideoLink;
import com.javaboard.dto.common.PageNavigation;
import org.springframework.data.domain.PageRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.LiveComments;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Reading comments: a post's comments in display order (each comment followed by its replies, oldest first; the
 * comments oldest or newest first by {@link CommentOrder}) with
 * what the viewer may do on each. Deleted comments that still have replies are shown
 * as "삭제된 댓글입니다." or left out as the board's {@link DeletedCommentDisplay} says; their replies stay either way.
 * A secret comment shows its text only to its author and moderators ({@link SecretAccess}).
 */
@Service
public class CommentQueryService {

    private final ArticleCommentRepository comments;
    private final CommentPageSize pageSize;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final EditedMark editedMark;
    private final CommentOrder order;
    private final VisitorComments visitors;
    private final CommentReplyLimit replyLimit;
    private final SiteCommentWriters siteWriters;
    private final CommentPhotoSizes photoSizes;
    private final HeldComments held;

    public CommentQueryService(ArticleCommentRepository comments, MemberDisplayNames names, DisplayTime displayTime,
                               CommentPageSize pageSize, EditedMark editedMark, CommentOrder order, VisitorComments visitors,
                               CommentReplyLimit replyLimit, SiteCommentWriters siteWriters, CommentPhotoSizes photoSizes,
                               HeldComments held) {
        this.held = held;
        this.photoSizes = photoSizes;
        this.siteWriters = siteWriters;
        this.replyLimit = replyLimit;
        this.order = order;
        this.visitors = visitors;
        this.pageSize = pageSize;
        this.editedMark = editedMark;
        this.comments = comments;
        this.names = names;
        this.displayTime = displayTime;
    }

    /**
     * Page {@code page} of the post's comments (clamped to the pages there are): {@link CommentPageSize} comments that
     * are not replies, in {@link CommentOrder} (oldest first by default), each followed by its replies (oldest first).
     * Only that page's rows are read. What visitors see is the same for all of them and kept a few seconds
     * ({@link VisitorComments}; only their number where they are kept for members). {@code writerId}: the post's author ({@code null} for none), whose own comments are marked.
     */
    @Transactional(readOnly = true)
    public ArticleComments of(Board board, Long articleId, Long writerId, Long viewerId, boolean moderator, BoardPermissions permissions,
                              int page) {
        if (viewerId == null && !moderator) {
            return visitors.page(board, articleId, page, () -> read(board, articleId, writerId, null, false, permissions, page));
        }
        return read(board, articleId, writerId, viewerId, moderator, permissions, page);
    }

    private ArticleComments read(Board board, Long articleId, Long writerId, Long viewerId, boolean moderator,
                                 BoardPermissions permissions, int page) {
        int size = pageSize.get();
        var sort = order.threads();
        // The first page is read first: when it is not full it holds every thread, so they need no count.
        var firstPage = page <= 1 ? comments.findThreads(board.getId(), articleId, PageRequest.of(0, size, sort)) : null;
        long threadCount = firstPage != null && firstPage.size() < size ? firstPage.size()
                : comments.countThreadsUpTo(board.getId(), articleId, Long.MAX_VALUE);
        int pages = (int) Math.max(1, (threadCount + size - 1) / size);
        int current = Math.clamp(page, 1, pages);
        var threads = current == 1 && firstPage != null ? firstPage : threadCount == 0 ? List.<ArticleComment>of()
                : comments.findThreads(board.getId(), articleId, PageRequest.of(current - 1, size, sort));
        var all = new ArrayList<>(threads);
        if (!threads.isEmpty()) {
            all.addAll(comments.findReplies(board.getId(), articleId, threads.stream().map(ArticleComment::getId).toList()));
        }
        // On a single page every comment is here; otherwise the live ones are counted apart.
        var live = pages > 1 ? comments.findLiveOf(board.getId(), articleId)
                : new LiveComments(all.stream().filter(ArticleComment::isCounted).count(),
                        all.stream().map(ArticleComment::getId).max(Long::compare).orElse(null));
        var authors = names.authors(all.stream().map(ArticleComment::getAuthorId).toList());
        boolean hideDeleted = board.getDeletedCommentDisplay() == DeletedCommentDisplay.HIDE;
        var full = fullThreads(all);
        var names = threadNames(all, authors);
        var photos = photoSizes(board, all);
        var reported = reported(board, all, viewerId);
        var items = new ArrayList<CommentView>();
        var now = Instant.now();
        for (var comment : inDisplayOrder(all)) {
            if (!(comment.isDeleted() && hideDeleted)) {
                items.add(view(comment, photos, authors, writerId, viewerId, moderator, permissions,
                        board.getNewMark().shows(comment.getCreatedAt(), now),
                        editedMark.shows(comment.getCreatedAt(), comment.getUpdatedAt(), now),
                        full.contains(root(comment)), names.getOrDefault(root(comment), java.util.Set.of()), reported.get(comment.getId())));
            }
        }
        return new ArticleComments(List.copyOf(items), (int) live.count(), PageNavigation.of(current, pages), false,
                live.last() == null ? 0 : live.last());
    }

    /**
     * One comment of the post as this viewer sees it, for showing it apart from the others; empty once it is deleted, and
     * for a visitor where the comments are for members ({@link ArticleComments#membersOnly}). Taken from the comment page
     * {@code shown} when it is there.
     */
    @Transactional(readOnly = true)
    public Optional<CommentView> one(Board board, ArticleHead post, Long commentId, ArticleComments shown, Long viewerId,
                                     BoardPermissions permissions) {
        if (shown.membersOnly()) {
            return Optional.empty();
        }
        var here = shown.items().stream().filter(comment -> comment.id().equals(commentId)).findFirst();
        if (here.isPresent()) {
            return here.filter(comment -> !comment.deleted());
        }
        return comments.findOne(board.getId(), post.getId(), commentId).filter(comment -> !comment.isDeleted())
                .map(comment -> view(comment, photoSizes(board, List.of(comment)), names.authors(java.util.Collections.singletonList(comment.getAuthorId())), post.getAuthorId(), viewerId,
                        permissions.moderate(), permissions, false, false, false, java.util.Set.of(), reported(board, List.of(comment), viewerId).get(comment.getId())));
    }

    /**
     * The first comment, as the pages order them, that someone else wrote after this one ({@code viewerId} {@code null}: a
     * visitor); empty when there is none.
     *
     * @param from only of those shown below this comment; {@code null} (or one that is gone) for all
     */
    @Transactional(readOnly = true)
    public Optional<Long> firstAfter(Board board, Long articleId, long commentId, Long from, Long viewerId) {
        var byThread = Comparator.<Object[], Long>comparing(row -> (Long) row[0]);
        var asShown = (order.newestFirst() ? byThread.reversed() : byThread).thenComparing(row -> (Long) row[1]);
        var place = from == null ? null : comments.findOne(board.getId(), articleId, from)
                .map(comment -> new Object[] {root(comment), comment.getId()}).orElse(null);
        return comments.findWrittenAfter(board.getId(), articleId, commentId, viewerId == null ? 0 : viewerId).stream()
                .filter(row -> place == null || asShown.compare(row, place) > 0)
                .min(asShown).map(row -> (Long) row[1]);
    }

    /** The comment page that holds this comment of the post (its own, or its parent's for a reply); 1 when gone. */
    @Transactional(readOnly = true)
    public int pageOf(Board board, Long articleId, Long commentId) {
        return comments.findOne(board.getId(), articleId, commentId).map(comment -> {
            long root = comment.getParentId() == null ? comment.getId() : comment.getParentId();
            long position = order.newestFirst() ? comments.countThreadsFrom(board.getId(), articleId, root)
                    : comments.countThreadsUpTo(board.getId(), articleId, root);
            int size = pageSize.get();
            return (int) Math.max(1, (position + size - 1) / size);
        }).orElse(1);
    }

    /**
     * Of these posts, those someone other than their author commented on (a question once answered may not be changed; whether
     * one waits for an answer now is {@code ArticleSummaryRepository.answered}).
     */
    @Transactional(readOnly = true)
    public java.util.Set<Long> answered(Long boardId, Collection<Long> articleIds) {
        return articleIds.isEmpty() ? java.util.Set.of()
                : java.util.Set.copyOf(comments.findAnswered(boardId, articleIds));
    }

    /** The comment with this id under this post of the board; 404 when it is under another post or gone. */
    @Transactional(readOnly = true)
    public ArticleComment find(Long boardId, Long articleId, Long commentId) {
        return comments.findOne(boardId, articleId, commentId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "댓글을 찾을 수 없습니다."));
    }

    /** The comment a row belongs to: itself, or its parent for a reply. */
    private static Long root(ArticleComment comment) {
        return comment.getParentId() == null ? comment.getId() : comment.getParentId();
    }

    private Map<Long, CommentPhoto> photoSizes(Board board, List<ArticleComment> comments) {
        return photoSizes.of(board, comments.stream().map(ArticleComment::getImageId).filter(Objects::nonNull).toList());
    }

    /**
     * The viewer's own comments here that the AI reported; asked only when it looks at the board, or has closed one of
     * them (it was secret).
     */
    private Map<Long, HeldComments.Report> reported(Board board, List<ArticleComment> comments, Long viewerId) {
        var own = viewerId == null ? List.<Long>of() : comments.stream().filter(comment -> (board.findsAds() || comment.isSecret())
                && !comment.isDeleted() && comment.isWrittenBy(viewerId)).map(ArticleComment::getId).toList();
        return own.isEmpty() ? Map.of() : held.of(own);
    }

    private MemberDisplayNames.Author author(ArticleComment comment, Map<Long, MemberDisplayNames.Author> authors) {
        return comment.getSiteWriter() != null ? MemberDisplayNames.Author.guest(siteWriters.name(comment.getSiteWriter()))
                : MemberDisplayNames.Author.of(authors, comment.getAuthorId());
    }

    /** Each thread's authors' names (the comment's and its replies'), for a reply's leading "@닉네임". */
    private Map<Long, java.util.Set<String>> threadNames(List<ArticleComment> all, Map<Long, MemberDisplayNames.Author> authors) {
        var names = new java.util.HashMap<Long, java.util.Set<String>>();
        all.stream().filter(comment -> !comment.isDeleted()).forEach(comment -> names
                .computeIfAbsent(root(comment), key -> new java.util.HashSet<>())
                .add(author(comment, authors).name()));
        return names;
    }

    /** A reply's leading "@닉네임" when the name is someone's in its thread (the 답글 form fills it in), else null. */
    static String mention(String content, java.util.Set<String> threadNames) {
        if (content == null || !content.startsWith("@")) {
            return null;
        }
        return threadNames.stream().map(name -> "@" + name)
                .filter(at -> content.equals(at) || content.startsWith(at + " ") || content.startsWith(at + "\n"))
                .max(java.util.Comparator.comparingInt(String::length)).orElse(null);
    }

    /** The comments (ids) on this page whose replies are full ({@link CommentReplyLimit}), counted from the rows read. */
    private java.util.Set<Long> fullThreads(List<ArticleComment> all) {
        var live = new java.util.HashMap<Long, Integer>();
        all.stream().filter(comment -> comment.getParentId() != null && !comment.isDeleted())
                .forEach(reply -> live.merge(reply.getParentId(), 1, Integer::sum));
        int max = replyLimit.get();
        var full = new java.util.HashSet<Long>();
        live.forEach((parent, count) -> {
            if (count >= max) {
                full.add(parent);
            }
        });
        return full;
    }

    /** Refuses a reply under {@code to}'s comment once its replies are full ({@link CommentReplyLimit}). */
    public void requireReplyRoom(Long boardId, ArticleComment to) {
        replyLimit.requireRoom(boardId, to);
    }

    private static List<ArticleComment> inDisplayOrder(List<ArticleComment> oldestFirst) {
        var threads = new LinkedHashMap<Long, List<ArticleComment>>();
        for (var comment : oldestFirst) {
            var key = comment.getParentId() == null ? comment.getId() : comment.getParentId();
            threads.computeIfAbsent(key, k -> new ArrayList<>()).add(comment);
        }
        return threads.values().stream().flatMap(List::stream).toList();
    }

    private CommentView view(ArticleComment comment, Map<Long, CommentPhoto> photos, Map<Long, MemberDisplayNames.Author> authors, Long writerId, Long viewerId,
                             boolean moderator, BoardPermissions permissions, boolean fresh, boolean edited, boolean repliesFull,
                             java.util.Set<String> threadNames, HeldComments.Report report) {
        boolean mine = viewerId != null && comment.isWrittenBy(viewerId);
        if (comment.isDeleted()) {
            return new CommentView(comment.getId(), false, true, null, null, null, false, false, null, false, false, false,
                    false, false, null, false, null, false, repliesFull, null, null, null, null, false, false, null, null, false);
        }
        var author = author(comment, authors);
        boolean hidden = !SecretAccess.sees(comment, viewerId, moderator);
        return new CommentView(comment.getId(), comment.getParentId() != null, false, author.name(), author.level(), displayTime.formatOpen(comment.getCreatedAt()),
                fresh, edited, hidden ? null : comment.getContent(), mine, !hidden && !repliesFull && permissions.comment(),
                mine || permissions.manage(), comment.isSecret(), hidden, author.key(),
                author.showsProfile(), author.icon(), author.gone(), repliesFull,
                hidden || comment.getParentId() == null ? null : mention(comment.getContent(), threadNames),
                hidden ? null : comment.getImageId(), hidden || comment.getImageId() == null ? null : photos.get(comment.getImageId()),
                hidden ? null : VideoLink.parse(comment.getVideoUrl()).orElse(null), comment.isNote(),
                writerId != null && comment.isWrittenBy(writerId),
                comment.getSiteWriter() == null ? null : siteWriters.rules(comment.getSiteWriter()),
                report == null ? null : report.note(), report != null);
    }
}
