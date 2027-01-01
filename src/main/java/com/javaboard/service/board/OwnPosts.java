package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.CommentsClosed;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.OwnPost;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.comment.CommentClosing;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An author's own post once others answered it: why it can no longer be edited ({@link Board#getEditLockComments()}),
 * making it secret or not without editing it, and why its comments cannot be closed yet ({@link CommentClosing}).
 */
@Service
public class OwnPosts {

    /** Who reads a post made secret now, as the forms say it. */
    public static final String AUTHOR_ONLY = "나와 관리자만 봅니다";
    public static final String COMMENTERS_TOO = "나와 댓글 단 회원, 관리자만 봅니다";

    private final ArticleService service;
    private final ArticleQueryService query;
    private final BoardSkins skins;
    private final CommentClosing closing;
    private final ReportedAds ads;
    private final ApplicationEventPublisher events;

    public OwnPosts(ArticleService service, ArticleQueryService query, BoardSkins skins, CommentClosing closing,
                    ReportedAds ads, ApplicationEventPublisher events) {
        this.events = events;
        this.ads = ads;
        this.closing = closing;
        this.service = service;
        this.query = query;
        this.skins = skins;
    }

    /** {@code null} for someone else's post. */
    @Transactional(readOnly = true)
    public OwnPost of(Board board, ArticleHead article, Long viewerId, BoardPermissions permissions) {
        if (viewerId == null || !article.isWrittenBy(viewerId)) {
            return null;
        }
        var refusal = service.editRefusal(board, article, viewerId, permissions.manage());
        boolean chooses = refusal != null && !permissions.moderate() && mayChoose(board, article);
        return new OwnPost(refusal, chooses ? ask(board, article) : null, secretReaders(board, article),
                !permissions.moderate() && CommentsClosed.changeable(board, article, viewerId, false)
                        ? closing.tooFew(board, article, viewerId) : null);
    }

    /** Who would read the post while it is secret; {@code null} on a board where that is only its author and moderators. */
    public String secretReaders(Board board, ArticleHead article) {
        return !board.sharesSecretPosts() ? null : article.isSecret() && !article.isSecretShared() ? AUTHOR_ONLY : COMMENTERS_TOO;
    }

    /** Makes a post secret or not: its author where authors choose, a moderator always. */
    @Transactional
    public void markSecret(Board board, Long id, Long memberId, boolean secret, BoardPermissions permissions) {
        var article = query.head(board, id);
        boolean own = article.isWrittenBy(memberId) && (permissions.moderate() || board.getSecretMode().authorChooses());
        if (own && !permissions.moderate() && !mayChoose(board, article)) {
            throw new BusinessException(HttpStatus.CONFLICT, "비밀글로 바꾸거나 해제할 수 없는 글입니다.");
        }
        service.markSecret(board, id, memberId, secret, own && board.sharesSecretPosts(), own || permissions.moderate());
        if (article.isSecret() && !secret && !permissions.moderate()) {
            events.publishEvent(new ArticleOpenedEvent(board, id));
        }
    }

    /** Not a trade that is over: it is secret because of that (중고장터); nor a post the AI reported as an advertisement. */
    private boolean mayChoose(Board board, ArticleHead article) {
        return board.getSecretMode().authorChooses() && skins.of(board.getSkin()).endedNotice(article) == null && !ads.reported(article.getId());
    }

    private static String ask(Board board, ArticleHead article) {
        return article.isSecret() ? "비밀글을 해제할까요? 다시 모두에게 보입니다."
                : "비밀글로 바꿀까요? " + (board.sharesSecretPosts() ? COMMENTERS_TOO : AUTHOR_ONLY) + ".";
    }
}
