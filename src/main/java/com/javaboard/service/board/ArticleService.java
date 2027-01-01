package com.javaboard.service.board;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.ReplyPath;
import com.javaboard.domain.member.User;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleVoteRepository;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.posting.PostingKind;
import com.javaboard.service.posting.PostingLimits;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writing on boards: new posts, replies, edits, deletions and notices. The caller has checked the board permission
 * for the action ({@link BoardAccess}); this checks what depends on the post (only its author edits it, its author or
 * a board manager deletes it, a post with replies or other members' comments stays). New posts and replies are limited
 * against spam ({@link PostingLimits}). Every change is audited in the same transaction with the member as actor.
 */
@Service
public class ArticleService {

    private final ArticleVoteRepository votes;
    private final ArticleRepository articles;
    private final ArticleCommentRepository comments;
    private final ArticleQueryService query;
    private final MemberRecords users;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;
    private final PostingLimits limits;
    private final ReportedAds ads;

    public ArticleService(ArticleRepository articles, ArticleCommentRepository comments, ArticleQueryService query,
                          MemberRecords users, AuditRecorder auditRecorder, ArticleVoteRepository votes,
                          ApplicationEventPublisher events, PostingLimits limits, ReportedAds ads) {
        this.ads = ads;
        this.limits = limits;
        this.votes = votes;
        this.articles = articles;
        this.comments = comments;
        this.query = query;
        this.users = users;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** A new thread; {@code notice} is kept only for a board manager. Returns the post's id. */
    @Transactional
    public Long write(Board board, Long authorId, ArticleForm form, BoardPermissions permissions) {
        // A visitor (null) writes only where a caller allows it (GuestInquiryService); the visitor limits apply.
        var author = authorId == null ? null : member(authorId);
        limits.check(PostingKind.ARTICLE, authorId, permissions.manage());
        var article = Article.post(board, author, form.getTitle(), form.getContent(), form.isNotice() && permissions.manage());
        article.markSecret(board.getSecretMode().newPost(article.isNotice(), form.isSecret()));
        article.writtenWith(AppTokenAuthentication.currentMcpClientId());
        article = articles.saveAndFlush(article);
        article.startThread();
        events.publishEvent(new ArticleSavedEvent(board, article.getId(), authorId, form, true));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_CREATE, author, board.getId(), article.getId(), detail(board, article));
        return article.getId();
    }

    /** A reply right under its parent's other replies; the thread is locked while its place is picked. */
    @Transactional
    public Long reply(Board board, Long parentId, Long authorId, ArticleForm form, BoardPermissions permissions) {
        var parent = query.findVisible(board, parentId, authorId, permissions.manage());
        BoardAccess.require(ArticleQueryService.canReply(board, parent, permissions), "이 글에는 답글을 쓸 수 없습니다.");
        limits.check(PostingKind.ARTICLE, authorId, permissions.manage());
        articles.lockThread(board.getId(), parent.getThreadNo());
        var path = ReplyPath.nextChild(parent.getReplyPath(), articles.findReplyPaths(board.getId(), parent.getThreadNo()))
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "더 이상 답글을 달 수 없는 글입니다."));
        var author = member(authorId);
        var reply = Article.reply(parent, author, form.getTitle(), form.getContent(), path);
        reply.markSecret(board.getSecretMode().secret(form.isSecret()));
        reply.writtenWith(AppTokenAuthentication.currentMcpClientId());
        reply = articles.saveAndFlush(reply);
        events.publishEvent(new ArticleSavedEvent(board, reply.getId(), authorId, form, true));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_REPLY, author, board.getId(), reply.getId(),
                "board=" + board.getCode() + ", parent=" + parentId);
        events.publishEvent(new ArticleRepliedEvent(reply.getId(), board.getCode(),
                parent.getAuthorId(), authorId, form.getTitle()));
        return reply.getId();
    }

    /**
     * Refuses an edit by anyone but the author, and on a 1:1 문의 board (own posts only) once the question is answered
     * (someone else commented), so the answer keeps matching the question. A board may ask the same of every post with
     * so many comments and replies of others ({@link Board#getEditLockComments()}); not of its managers. One the AI
     * reported as an advertisement stays as it was reported ({@link ReportedAds}).
     */
    @Transactional(readOnly = true)
    public void requireEditable(Board board, ArticleHead article, Long editorId, boolean manager) {
        BoardAccess.require(article.isWrittenBy(editorId), "직접 쓴 글만 수정할 수 있습니다.");
        var refusal = editRefusal(board, article, editorId, manager);
        if (refusal != null) {
            throw new BusinessException(HttpStatus.CONFLICT, refusal);
        }
    }

    /** Why its author may not edit the post now, {@code null} when they may. */
    @Transactional(readOnly = true)
    public String editRefusal(Board board, ArticleHead article, Long authorId, boolean manager) {
        if (!manager && ads.reported(article.getId())) {
            return "광고로 신고된 글은 수정할 수 없습니다.";
        }
        boolean inquiry = board.getListScope() == ListScope.OWN;
        if (!inquiry && (manager || board.getEditLockComments() == 0)) {
            return null;
        }
        long commented = comments.countLiveByOthers(board.getId(), article.getId(), authorId);
        if (inquiry) {
            return commented > 0 ? "답변이 달린 문의는 수정할 수 없습니다." : null;
        }
        int from = board.getEditLockComments();
        return commented >= from || commented + articles.countRepliesByOthers(board.getId(), article.getThreadNo(),
                article.getReplyPath(), article.getId(), authorId) >= from ? tooMany(from, "수정") : null;
    }

    /**
     * Only the author edits a post; a board manager may also change whether a first post is a notice. The post is locked
     * first ({@link ArticleQueryService#lock}), so a vote, an answer chosen or a trade closed meanwhile is kept.
     */
    @Transactional
    public void edit(Board board, Long id, Long editorId, ArticleForm form, BoardPermissions permissions) {
        var article = query.lock(board, id);
        requireEditable(board, article, editorId, permissions.manage());
        form.fillUnsaid(article.isNotice(), article.isSecret());
        article.edit(form.getTitle(), form.getContent());
        article.chooseSecret(board.getSecretMode().edited(article.isSecret(), form.isSecret()), board.sharesSecretPosts());
        if (permissions.manage()) {
            article.markNotice(form.isNotice());
        }
        events.publishEvent(new ArticleSavedEvent(board, id, editorId, form, false));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_UPDATE, member(editorId), board.getId(), id, detail(board, article));
    }

    /**
     * The author or a board manager deletes a post that has no replies, with its comments. The author cannot take
     * as many comments of other members as the board says ({@link Board#getDeleteLockComments()}) with it (the site's own
     * do not count), nor a post the AI reported as an advertisement ({@link ReportedAds}); a board manager can.
     */
    @Transactional
    public void delete(Board board, Long id, Long memberId, BoardPermissions permissions) {
        var article = query.find(board, id);
        boolean own = article.isWrittenBy(memberId);
        BoardAccess.require(own || permissions.manage(), "직접 쓴 글만 삭제할 수 있습니다.");
        if (!permissions.manage() && ads.reported(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "광고로 신고된 글은 삭제할 수 없습니다.");
        }
        requireNoReplies(article, "답글이 달린 글은 삭제할 수 없습니다.");
        int from = board.getDeleteLockComments();
        if (!permissions.manage() && from > 0 && comments.countLiveByOthers(board.getId(), id, memberId) >= from) {
            throw new BusinessException(HttpStatus.CONFLICT, tooMany(from, "삭제"));
        }
        remove(board, article, memberId, own);
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_DELETE, member(memberId), board.getId(), id,
                "board=" + board.getCode() + (own ? "" : ", moderated=true"));
    }

    /**
     * A visitor changes their own post (a 상담 문의 they proved theirs with its password, {@code GuestInquiryMine},
     * which also refuses one already answered): the title and text; the skin's values come with the form.
     */
    @Transactional
    public void editAsVisitor(Board board, Long id, ArticleForm form) {
        var article = visitorPost(board, id);
        article.edit(form.getTitle(), form.getContent());
        events.publishEvent(new ArticleSavedEvent(board, id, null, form, false));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_UPDATE, null, board.getId(), id, detail(board, article));
    }

    /** A visitor deletes their own post (as {@link #editAsVisitor}), answered or not, with its comments. */
    @Transactional
    public void deleteAsVisitor(Board board, Long id) {
        var article = visitorPost(board, id);
        remove(board, article, null, false);
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_DELETE, null, board.getId(), id, "board=" + board.getCode());
    }

    private Article visitorPost(Board board, Long id) {
        var article = query.lock(board, id);
        BoardAccess.require(article.getAuthor() == null, "직접 쓴 글만 고칠 수 있습니다.");
        return article;
    }

    /**
     * Deletes a post the site no longer keeps (a 상담 문의 past its board's retention) with its comments; done by no
     * one, so not audited.
     */
    @Transactional
    public void purge(Board board, Article article) {
        remove(board, article, null, false);
    }

    private static String tooMany(int from, String what) {
        return "다른 회원의 댓글이 " + (from == 1 ? "달린" : from + "개 이상 달린") + " 글은 " + what + "할 수 없습니다.";
    }

    /** Refuses (409) a post that has replies under it. */
    void requireNoReplies(Article article, String message) {
        if (articles.existsByBoard_IdAndThreadNoAndReplyPathStartingWithAndIdNot(article.getBoard().getId(),
                article.getThreadNo(), article.getReplyPath(), article.getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, message);
        }
    }

    /**
     * Deletes a post with its comments and votes; the modules drop their own data on {@link ArticleDeletingEvent}
     * ({@code byAuthor} false for a board manager, also when a moved post leaves its board).
     */
    void remove(Board board, Article article, Long memberId, boolean byAuthor) {
        var id = article.getId();
        events.publishEvent(new ArticleDeletingEvent(board.getId(), id, memberId, byAuthor));
        comments.deleteRepliesOf(board.getId(), id);
        comments.deleteAllOf(board.getId(), id);
        votes.deleteAllOf(board.getId(), id);
        articles.delete(article);
        try {
            articles.flush();
        } catch (DataIntegrityViolationException commentedMeanwhile) {
            // A comment (or vote, scrap…) saved at the same moment still points at the post.
            throw new BusinessException(HttpStatus.CONFLICT, "그 사이 이 글에 댓글이 달려 지우지 못했습니다. 다시 눌러 주세요.");
        }
    }

    /** A board manager marks a first post as a notice, or no longer; not an edit, so the post's change time stays. */
    @Transactional
    public void markNotice(Board board, Long id, Long managerId, boolean notice, BoardPermissions permissions) {
        BoardAccess.require(permissions.manage(), "공지를 정할 권한이 없습니다.");
        var article = query.head(board, id);
        BoardAccess.require(article.isFirstPost(), "답글은 공지로 정할 수 없습니다.");
        articles.markNotice(board.getId(), id, notice);
        events.publishEvent(new ArticleFlagsChangedEvent(board.getId(), id));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_NOTICE, member(managerId), board.getId(), id,
                "board=" + board.getCode() + ", notice=" + notice);
    }

    /**
     * Makes a post secret or not, whatever the board's setting (e.g. a moderator hides it); not an edit, so the post's
     * change time stays. {@code shared}: who commented on it still sees it (its author made it secret, {@link OwnPosts});
     * one locked by a moderator is closed to them too.
     */
    @Transactional
    void markSecret(Board board, Long id, Long memberId, boolean secret, boolean shared, boolean allowed) {
        BoardAccess.require(allowed, "게시판 관리자만 비밀글로 바꿀 수 있습니다.");
        articles.markSecret(board.getId(), id, secret, secret && shared);
        events.publishEvent(new ArticleFlagsChangedEvent(board.getId(), id));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_SECRET, member(memberId), board.getId(), id,
                "board=" + board.getCode() + ", secret=" + secret);
    }

    /**
     * The site itself closes a post as secret, or opens it again because {@code memberId} decided so ({@code null}: nobody
     * did, an AI took it for an advertisement). {@code why} goes to the board's log.
     */
    @Transactional
    public void markSecretBySite(Board board, Long id, Long memberId, boolean secret, String why) {
        articles.markSecret(board.getId(), id, secret, false);
        events.publishEvent(new ArticleFlagsChangedEvent(board.getId(), id));
        var detail = "board=" + board.getCode() + ", secret=" + secret + ", " + why;
        if (memberId == null) {
            auditRecorder.recordBoardSystemAction(AuditAction.ARTICLE_SECRET, board.getId(), id, detail);
        } else {
            auditRecorder.recordBoardAction(AuditAction.ARTICLE_SECRET, member(memberId), board.getId(), id, detail);
        }
    }

    private User member(Long id) {
        return users.find(id).orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "회원만 글을 쓸 수 있습니다."));
    }

    private static String detail(Board board, Article article) {
        return "board=" + board.getCode() + (article.isNotice() ? ", notice=true" : "");
    }
}
