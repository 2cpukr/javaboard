package com.javaboard.service.board;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import com.javaboard.service.member.level.MemberLevelGuard;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleVote;
import com.javaboard.domain.board.ArticleVoteId;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.VoteType;
import com.javaboard.dto.board.ArticleVotes;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleVoteRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public ArticleVoteService(ArticleVoteRepository votes, ArticleRepository articles, ArticleQueryService query,
                              MemberLevelGuard levels, ApplicationEventPublisher events) {
        this.levels = levels;
        this.events = events;
        this.votes = votes;
        this.articles = articles;
        this.query = query;
    }

    /** The vote buttons of a post for the viewer ({@code null} when signed out). */
    @Transactional(readOnly = true)
    public ArticleVotes panel(Board board, Long articleId, Long viewerId) {
        var article = query.head(board, articleId);
        var voting = board.getVoting();
        var mine = viewerId == null ? null
                : votes.findOne(board.getId(), new ArticleVoteId(articleId, viewerId)).map(ArticleVote::getVoteType).orElse(null);
        return new ArticleVotes(voting.recommend(), voting.disrecommend(), article.getRecommendCount(),
                article.getDisrecommendCount(), mine, viewerId != null && !article.isWrittenBy(viewerId));
    }

    /**
     * A member presses a vote button; returns what happened, e.g. "추천했습니다.". Refused when the board does not use
     * that vote, the member may not read the board, or the post is their own.
     */
    @Transactional
    public String vote(Board board, Long articleId, Long memberId, VoteType type, BoardPermissions permissions) {
        try {
            return change(board, articleId, memberId, type, permissions);
        } catch (DataIntegrityViolationException | OptimisticLockingFailureException doubleClick) {
            // The same member's other request (a double click) first wrote the vote that was not there yet; that one
            // counts. A vote already there is locked instead (findOneForUpdate), so those requests simply wait.
            throw new BusinessException(HttpStatus.CONFLICT, "이미 처리된 " + type.label() + "입니다. 화면을 새로 고쳐 확인하세요.");
        }
    }

    private String change(Board board, Long articleId, Long memberId, VoteType type, BoardPermissions permissions) {
        if (!board.getVoting().allows(type)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 게시판은 " + type.label() + "을 쓰지 않습니다.");
        }
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        levels.requireMember(memberId);
        Article article = query.findVisible(board, articleId, memberId, permissions.manage());
        if (article.isWrittenBy(memberId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "내 글에는 " + type.label() + "할 수 없습니다.");
        }
        var id = new ArticleVoteId(articleId, memberId);
        // Locked: requests of the same member run one after another, each seeing the vote the last one left.
        var existing = votes.findOneForUpdate(board.getId(), id);
        if (existing.isEmpty()) {
            votes.saveAndFlush(new ArticleVote(board.getId(), articleId, memberId, type));
            count(board, articleId, type, 1);
            voted(board, article, memberId, null, type);
            return type.label() + "했습니다.";
        }
        var vote = existing.get();
        var before = vote.getVoteType();
        if (before == type) {
            votes.delete(vote);
            votes.flush();
            count(board, articleId, type, -1);
            voted(board, article, memberId, type, null);
            return type.label() + "을 취소했습니다.";
        }
        vote.change(type);
        votes.flush();
        count(board, articleId, before, -1);
        count(board, articleId, type, 1);
        voted(board, article, memberId, before, type);
        return before.label() + "을 " + type.label() + "으로 바꿨습니다.";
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
