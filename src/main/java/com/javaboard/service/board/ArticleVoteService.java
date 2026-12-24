package com.javaboard.service.board;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import com.javaboard.service.member.level.MemberLevelGuard;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.ArticleVote;
import com.javaboard.domain.board.ArticleVoteId;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.VoteType;
import com.javaboard.dto.board.ArticleVotes;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleVoteRepository;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.UnaryOperator;

/**
 * Recommending (추천) and not recommending (비추천) posts on boards that use them: one vote per member and post, kept
 * in {@code article_votes} with who and when. Pressing the same vote again takes it back, pressing the other turns it
 * around; the post's counts change in the same transaction ({@link ArticleCountedEvent}). Members may not vote on their
 * own posts.
 */
@Service
public class ArticleVoteService {

    private final ArticleVoteRepository votes;
    private final ArticleRepository articles;
    private final ArticleQueryService query;

    private final MemberLevelGuard levels;
    private final ApplicationEventPublisher events;
    private final EntityManager entityManager;

    public ArticleVoteService(ArticleVoteRepository votes, ArticleRepository articles, ArticleQueryService query,
                              MemberLevelGuard levels, ApplicationEventPublisher events, EntityManager entityManager) {
        this.levels = levels;
        this.events = events;
        this.votes = votes;
        this.articles = articles;
        this.query = query;
        this.entityManager = entityManager;
    }

    /** The vote buttons of a post for the viewer ({@code null} when signed out), with its counts as they are now. */
    @Transactional(readOnly = true)
    public ArticleVotes panel(Board board, Long articleId, Long viewerId) {
        return panel(board, query.head(board, articleId), viewerId);
    }

    /** The same for a post this request has just read (its page), which is not read again. */
    @Transactional(readOnly = true)
    public ArticleVotes panel(Board board, ArticleHead article, Long viewerId) {
        var voting = board.getVoting();
        var mine = viewerId == null ? null
                : votes.findOne(board.getId(), new ArticleVoteId(article.getId(), viewerId)).map(ArticleVote::getVoteType).orElse(null);
        return new ArticleVotes(voting.recommend(), voting.disrecommend(), article.getRecommendCount(),
                article.getDisrecommendCount(), mine, viewerId != null && !article.isWrittenBy(viewerId));
    }

    /**
     * A member presses a vote button; returns what happened, e.g. "추천했습니다.". Refused when the board does not use
     * that vote, the member may not read the board, or the post is their own.
     */
    @Transactional
    public String vote(Board board, Long articleId, Long memberId, VoteType type, BoardPermissions permissions) {
        return changed(board, articleId, memberId, type, permissions, before -> before == type ? null : type);
    }

    /**
     * Leaves the member's vote as {@code type}, whatever it was (an app that sends the same request twice does not take
     * its vote back); returns what happened. Refused as {@link #vote} is.
     */
    @Transactional
    public String set(Board board, Long articleId, Long memberId, VoteType type, BoardPermissions permissions) {
        return changed(board, articleId, memberId, type, permissions, before -> type);
    }

    /** Leaves the member without a vote on the post; returns what happened. */
    @Transactional
    public String clear(Board board, Long articleId, Long memberId, BoardPermissions permissions) {
        return changed(board, articleId, memberId, null, permissions, before -> null);
    }

    private String changed(Board board, Long articleId, Long memberId, VoteType asked, BoardPermissions permissions,
                           UnaryOperator<VoteType> wanted) {
        try {
            return change(board, articleId, memberId, asked, permissions, wanted);
        } catch (DataIntegrityViolationException | OptimisticLockingFailureException doubleClick) {
            // The same member's other request (a double click) first wrote the vote that was not there yet; that one
            // counts. A vote already there is locked instead (findOneForUpdate), so those requests simply wait.
            throw new BusinessException(HttpStatus.CONFLICT, "이미 처리된 " + name(asked) + "입니다. 화면을 새로 고쳐 확인하세요.");
        }
    }

    /** @param asked the button, {@code null} for taking the vote back whichever it is */
    private String change(Board board, Long articleId, Long memberId, VoteType asked, BoardPermissions permissions,
                          UnaryOperator<VoteType> wanted) {
        if (asked != null && !board.getVoting().allows(asked)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 게시판은 " + asked.label() + "을 쓰지 않습니다.");
        }
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        levels.requireMember(memberId);
        Article article = query.findVisible(board, articleId, memberId, permissions.manage());
        if (article.isWrittenBy(memberId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "내 글에는 " + name(asked) + "할 수 없습니다.");
        }
        var id = new ArticleVoteId(articleId, memberId);
        // Locked: requests of the same member run one after another, each seeing the vote the last one left.
        var existing = votes.findOneForUpdate(board.getId(), id);
        var before = existing.map(ArticleVote::getVoteType).orElse(null);
        var after = wanted.apply(before);
        if (after == before) {
            return after == null ? "누른 추천이 없습니다." : "이미 " + after.label() + "했습니다.";
        }
        if (before == null) {
            // Not save(): that looks for the row once more and would rewrite the one the member's other request has
            // just stored.
            entityManager.persist(new ArticleVote(board.getId(), articleId, memberId, after));
        } else if (after == null) {
            votes.delete(existing.get());
        } else {
            existing.get().change(after);
        }
        votes.flush();
        if (before != null) {
            count(board, articleId, before, -1);
        }
        if (after != null) {
            count(board, articleId, after, 1);
        }
        voted(board, article, memberId, before, after);
        return before == null ? after.label() + "했습니다."
                : after == null ? before.label() + "을 취소했습니다."
                : before.label() + "을 " + after.label() + "으로 바꿨습니다.";
    }

    private static String name(VoteType asked) {
        return asked == null ? VoteType.UP.label() : asked.label();
    }

    private void voted(Board board, Article article, Long memberId, VoteType before, VoteType after) {
        var author = article.getAuthor();
        events.publishEvent(new ArticleVotedEvent(board.getId(), article.getId(), author == null ? null : author.getId(),
                memberId, before, after));
    }

    private void count(Board board, Long articleId, VoteType type, int change) {
        articles.addVotes(board.getId(), articleId, type == VoteType.UP ? change : 0, type == VoteType.DOWN ? change : 0);
        events.publishEvent(new ArticleCountedEvent(articleId));
    }
}
