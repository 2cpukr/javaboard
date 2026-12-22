package com.javaboard.service.poll;

import com.javaboard.service.member.level.MemberLevelGuard;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.poll.PollOption;
import com.javaboard.domain.poll.PollVote;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.poll.PollRepository;
import com.javaboard.repository.poll.PollVoteRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Voting on a post's poll: a signed-in member who may read the board votes once while it runs, choosing one option or
 * up to its number, and cannot change it. The UNIQUE poll+member constraint stops a second vote even when two arrive
 * at once. Not audited: {@code poll_votes} is the record.
 */
@Service
public class PollVoteService {

    public static final String ALREADY_VOTED = "이미 투표했습니다. 투표는 바꿀 수 없습니다.";

    private final PollRepository polls;
    private final PollVoteRepository votes;
    private final ArticleQueryService articles;
    private final MemberLevelGuard levels;
    private final ApplicationEventPublisher events;

    public PollVoteService(PollRepository polls, PollVoteRepository votes, ArticleQueryService articles,
                           MemberLevelGuard levels, ApplicationEventPublisher events) {
        this.events = events;
        this.levels = levels;
        this.polls = polls;
        this.votes = votes;
        this.articles = articles;
    }

    /** Records the vote; returns what to tell the member. */
    @Transactional
    public String vote(Board board, Long articleId, Long memberId, List<Long> optionIds, BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        levels.requireMember(memberId);
        articles.findVisible(board, articleId, memberId, permissions.manage());
        var poll = polls.findByArticleId(articleId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "투표를 찾을 수 없습니다."));
        var now = Instant.now();
        if (!poll.hasStarted(now)) {
            throw new BusinessException(HttpStatus.CONFLICT, "아직 시작하지 않은 투표입니다.");
        }
        if (poll.isClosed(now)) {
            throw new BusinessException(HttpStatus.CONFLICT, "마감된 투표입니다.");
        }
        if (votes.findByPollIdAndUserId(poll.getId(), memberId).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, ALREADY_VOTED);
        }
        var chosen = optionIds == null ? new LinkedHashSet<Long>() : new LinkedHashSet<>(optionIds);
        if (chosen.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "투표할 항목을 선택하세요.");
        }
        var known = poll.getOptions().stream().map(PollOption::getId).collect(Collectors.toSet());
        if (!known.containsAll(chosen)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 투표에 없는 항목입니다.");
        }
        if (chosen.size() > poll.getMaxChoices()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, poll.getMaxChoices() == 1
                    ? "한 개만 선택할 수 있습니다." : "최대 " + poll.getMaxChoices() + "개까지 선택할 수 있습니다.");
        }
        votes.saveAndFlush(new PollVote(poll.getId(), memberId, chosen));
        events.publishEvent(new PollVotedEvent(poll.getId()));
        return "투표했습니다.";
    }
}
