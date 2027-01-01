package com.javaboard.service.board.comment;

import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.LinkChangeLog;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CommentForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.posting.PostingKind;
import com.javaboard.service.posting.PostingLimits;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Writing comments: new comments and replies (COMMENT permission), edits (author only) and deletions (author or a
 * board manager). A comment deleted while it has replies stays as a deleted row; otherwise it is removed, and so is
 * a deleted comment whose last reply goes. New comments are limited against spam ({@link PostingLimits}). Every change is audited in the same transaction with the member as actor.
 * A comment is secret as the board's {@link com.javaboard.domain.board.SecretMode} says; a reply does not take its
 * parent's secrecy, and nobody replies to a secret comment they cannot see. Who else sees it while secret is noted when
 * it is written, as the board shares secret comments then ({@code ArticleComment.shareSecret}). A new comment may carry a photo or a
 * video link ({@link CommentMedia}); an edit changes the text and may take either off or put one on.
 */
@Service
public class CommentService {

    private final ArticleCommentRepository comments;
    private final CommentQueryService query;
    private final ArticleQueryService articles;
    private final MemberRecords users;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;
    private final PostingLimits limits;
    private final ArticleRepository posts;
    private final CommentMedia media;

    public CommentService(ArticleCommentRepository comments, CommentQueryService query, ArticleQueryService articles,
                          MemberRecords users, AuditRecorder auditRecorder, ApplicationEventPublisher events,
                          PostingLimits limits, ArticleRepository posts, CommentMedia media) {
        this.media = media;
        this.posts = posts;
        this.limits = limits;
        this.comments = comments;
        this.query = query;
        this.articles = articles;
        this.users = users;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** A comment on the post, or a reply when the form names a comment. Returns the new comment's id. */
    @Transactional
    public Long write(Board board, Long articleId, Long authorId, CommentForm form, BoardPermissions permissions,
                      boolean moderator) {
        BoardAccess.require(permissions.comment(), "이 게시판에 댓글을 쓸 권한이 없습니다.");
        var article = articles.findVisible(board, articleId, authorId, moderator);
        CommentClosing.requireOpen(article);
        var author = member(authorId);
        limits.check(PostingKind.COMMENT, authorId, permissions.manage());
        ArticleComment comment;
        ArticleComment to = null;
        if (form.getParentId() == null) {
            comment = ArticleComment.on(article, author, form.getContent());
        } else {
            to = query.find(board.getId(), articleId, form.getParentId());
            if (to.isDeleted()) {
                throw new BusinessException(HttpStatus.CONFLICT, "삭제된 댓글에는 답글을 달 수 없습니다.");
            }
            BoardAccess.require(SecretAccess.sees(to, authorId, moderator), "비밀 댓글에는 답글을 달 수 없습니다.");
            query.requireReplyRoom(board.getId(), to);
            comment = ArticleComment.replyTo(to, author, form.getContent());
        }
        // On a 1:1 문의 board the question is seen only by its author and moderators already, so answers stay readable.
        comment.markSecret(board.getSecretMode().newComment(board.getListScope(), form.isSecret()));
        if (board.sharesSecretComments()) {
            comment.shareSecret(article.getAuthorId(), to == null ? null : to.getAuthorId());
        }
        media.attach(board, authorId, form, comment);
        comment.writtenWith(AppTokenAuthentication.currentMcpClientId());
        var id = save(board, article, comment, to);
        events.publishEvent(new LinkChangeLog.CommentSaved(board, article.isSecret(), comment, form));
        return id;
    }

    /**
     * A comment the site itself writes on a post, without a member (e.g. the comment bot): no board permission or
     * posting limit applies and nobody earns points for it, and the post's comment count leaves it out;
     * otherwise it is an ordinary comment (audited, notified). Returns its id.
     */
    @Transactional
    public Long writeBySite(Board board, Long articleId, SiteCommentWriter writer, String content) {
        var article = articles.find(board, articleId);
        return save(board, article, ArticleComment.bySite(article, writer.key(), content), null);
    }

    private Long save(Board board, Article article, ArticleComment comment, ArticleComment to) {
        var author = comment.getAuthor();
        try {
            comment = comments.saveAndFlush(comment);
        } catch (DataIntegrityViolationException deletedMeanwhile) {
            // The post (or the comment answered) was deleted while this comment was being written.
            throw new BusinessException(HttpStatus.CONFLICT, "글이 지워지거나 다른 게시판으로 옮겨져 댓글을 달 수 없습니다.");
        }
        if (comment.isCounted()) {
            posts.addComments(board.getId(), article.getId(), 1);
        }
        auditRecorder.recordBoardAction(AuditAction.COMMENT_CREATE, author, board.getId(), comment.getId(), detail(board, article.getId())
                + (comment.getParentId() == null ? "" : ", parent=" + comment.getParentId())
                + (comment.getSiteWriter() == null ? "" : ", by=" + comment.getSiteWriter()));
        events.publishEvent(new CommentWrittenEvent(board.getId(), comment.getId(), board.getCode(), article.getId(),
                article.getAuthorId(), to != null,
                to == null ? null : to.getAuthorId(), comment.getAuthorId(),
                readable(comment.isSecret(), comment.getContent()), article.getCreatedAt()));
        return comment.getId();
    }

    /**
     * Makes the comment secret or not: its author while the board lets authors choose, a moderator (administrator or
     * board manager) always, and then for nobody but its author. Not an edit, so the comment's change time stays.
     */
    @Transactional
    public void markSecret(Board board, Long articleId, Long commentId, Long memberId, boolean secret, boolean moderator) {
        articles.findVisible(board, articleId, memberId, moderator);
        var comment = live(board, articleId, commentId);
        BoardAccess.require(moderator || (comment.isWrittenBy(memberId) && board.getSecretMode().authorChooses()),
                "이 댓글은 비밀 댓글로 바꿀 수 없습니다.");
        if (!moderator) {
            events.publishEvent(secret ? new CommentEditingEvent(commentId) : new CommentOpeningEvent(commentId));
        }
        comments.markSecret(board.getId(), commentId, secret);
        if (secret && !comment.isWrittenBy(memberId)) {
            comments.unshareSecret(board.getId(), commentId); // locked by a moderator: closed to the post's author too
        }
        events.publishEvent(new CommentTextChangedEvent(board.getId(), commentId, readable(secret, comment.getContent())));
        auditRecorder.recordBoardAction(AuditAction.COMMENT_SECRET, member(memberId), board.getId(), commentId,
                detail(board, articleId) + ", secret=" + secret);
    }

    /**
     * The site itself closes a comment as secret for all but its author and moderators, or opens it again because
     * {@code memberId} decided so ({@code null}: nobody did, an AI took it for an advertisement). {@code why} goes to the
     * board's log.
     */
    @Transactional
    public void markSecretBySite(Board board, ArticleComment comment, Long memberId, boolean secret, String why) {
        var articleId = comment.getArticle().getId();
        comments.markSecret(board.getId(), comment.getId(), secret);
        if (secret) {
            comments.unshareSecret(board.getId(), comment.getId());
        }
        events.publishEvent(new CommentTextChangedEvent(board.getId(), comment.getId(), readable(secret, comment.getContent())));
        var detail = detail(board, articleId) + ", secret=" + secret + ", " + why;
        if (memberId == null) {
            auditRecorder.recordBoardSystemAction(AuditAction.COMMENT_SECRET, board.getId(), comment.getId(), detail);
        } else {
            auditRecorder.recordBoardAction(AuditAction.COMMENT_SECRET, member(memberId), board.getId(), comment.getId(), detail);
        }
    }

    @Transactional
    public void edit(Board board, Long articleId, Long commentId, Long editorId, CommentForm form) {
        var article = articles.head(board, articleId);
        CommentClosing.requireOpen(article);
        var comment = live(board, articleId, commentId);
        BoardAccess.require(comment.isWrittenBy(editorId), "직접 쓴 댓글만 수정할 수 있습니다.");
        events.publishEvent(new CommentEditingEvent(commentId));
        comment.edit(form.getContent());
        var photo = comment.getImageId();
        var video = comment.getVideoUrl();
        var gone = media.edit(board, editorId, form, comment);
        comments.flush();
        media.drop(gone); // after the comment no longer points at it
        events.publishEvent(new CommentTextChangedEvent(board.getId(), commentId, readable(comment.isSecret(), comment.getContent())));
        auditRecorder.recordBoardAction(AuditAction.COMMENT_UPDATE, member(editorId), board.getId(), commentId,
                detail(board, articleId) + changed("photo", photo, comment.getImageId()) + changed("video", video, comment.getVideoUrl()));
        events.publishEvent(new LinkChangeLog.CommentSaved(board, article.isSecret(), comment, form));
    }

    /** That an edit put in or took off the comment's photo or video link, for the audit log (not which one). */
    private static String changed(String what, Object before, Object after) {
        return Objects.equals(before, after) ? "" : ", " + what + "=" + (after == null ? "removed" : "new");
    }

    @Transactional
    public void delete(Board board, Long articleId, Long commentId, Long memberId, BoardPermissions permissions) {
        articles.head(board, articleId);
        var comment = live(board, articleId, commentId);
        boolean own = comment.isWrittenBy(memberId);
        BoardAccess.require(own || permissions.manage(), "직접 쓴 댓글만 삭제할 수 있습니다.");
        events.publishEvent(new CommentDeletingEvent(board.getId(), articleId, commentId, comment.getAuthorId(),
                memberId, own && !comment.isNote())); // the site's note earned and costs its manager nothing
        boolean kept = comments.hasReplies(board.getId(), commentId);
        if (comment.isCounted()) {
            posts.addComments(board.getId(), articleId, -1); // a parent removed below was deleted already: not counted
        }
        var photo = comment.getImageId();
        if (kept) {
            comment.markDeleted();
            comments.flush();
        } else {
            var parent = comment.getParent();
            comments.deleteOne(board.getId(), comment.getId());
            if (parent != null && parent.isDeleted() && !comments.hasReplies(board.getId(), parent.getId())) {
                comments.deleteOne(board.getId(), parent.getId());
            }
        }
        media.drop(photo); // after the comment no longer points at it
        auditRecorder.recordBoardAction(AuditAction.COMMENT_DELETE, member(memberId), board.getId(), commentId, detail(board, articleId)
                + (kept ? ", kept=replies" : "") + (own ? "" : ", moderated=true"));
    }

    /** What anyone may read of a comment. */
    private static String readable(boolean secret, String content) {
        return secret ? SecretAccess.HIDDEN : content;
    }

    /**
     * The comment to change, locked until the transaction ends: changes of one comment take their turns. A second delete
     * (double click, author and manager at once) finds it gone (404) instead of taking one more off the post's comment
     * count, and an edit does not bring back a comment deleted, or open one made secret, at the same moment.
     */
    private ArticleComment live(Board board, Long articleId, Long commentId) {
        return comments.lockOne(board.getId(), articleId, commentId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "댓글을 찾을 수 없습니다."));
    }

    private User member(Long id) {
        return users.find(id).orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "회원만 댓글을 쓸 수 있습니다."));
    }

    private static String detail(Board board, Long articleId) {
        return "board=" + board.getCode() + ", article=" + articleId;
    }
}
