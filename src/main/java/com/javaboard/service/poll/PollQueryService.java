package com.javaboard.service.poll;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.poll.Poll;
import com.javaboard.domain.poll.PollOption;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.poll.PollEditing;
import com.javaboard.dto.poll.PollForm;
import com.javaboard.dto.poll.PollView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.poll.PollRepository;
import com.javaboard.repository.poll.PollVoteRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

/**
 * Reading a post's poll: the panel on the post (counts only when its result setting allows, anonymous) and the
 * values for its edit form. A panel costs a fixed number of queries; the counts are
 * kept for a few seconds ({@link PollTallies}).
 */
@Service
public class PollQueryService {

    private final PollRepository polls;
    private final PollVoteRepository votes;
    private final PollTallies tallies;
    private final ArticleQueryService articles;
    private final DisplayTime displayTime;

    public PollQueryService(PollRepository polls, PollVoteRepository votes, PollTallies tallies,
                            ArticleQueryService articles, DisplayTime displayTime) {
        this.tallies = tallies;
        this.polls = polls;
        this.votes = votes;
        this.articles = articles;
        this.displayTime = displayTime;
    }

    /**
     * The poll of a post for one viewer, or {@code null} when it has none.
     *
     * @param viewerId the signed-in member, or {@code null} for visitors and administrators
     * @param author   whether the viewer wrote the post
     */
    @Transactional(readOnly = true)
    public PollView panel(Long articleId, Long viewerId, boolean author, BoardPermissions permissions) {
        var poll = polls.findByArticleId(articleId).orElse(null);
        if (poll == null) {
            return null;
        }
        var now = Instant.now();
        Set<Long> mine = viewerId == null ? Set.of()
                : votes.findByPollIdAndUserId(poll.getId(), viewerId).map(vote -> vote.getOptionIds()).orElse(Set.of());
        boolean voted = !mine.isEmpty();
        var tally = tallies.of(poll.getId());
        long voters = tally.voters();
        boolean closed = poll.isClosed(now);
        boolean shown = poll.getResultVisibility().shows(closed, voted);
        Map<Long, Long> counts = shown ? tally.byOption() : Map.of();
        var options = poll.getOptions().stream().map(option -> option(option, shown, counts, voters, mine)).toList();
        var state = closed ? "CLOSED" : poll.hasStarted(now) ? "OPEN" : "UPCOMING";
        boolean locked = voters > 0;
        var startsAt = displayTime.formatMinutes(poll.getStartsAt());
        var endsAt = displayTime.formatMinutes(poll.getEndsAt());
        return new PollView(poll.getTitle(), startsAt, endsAt, state, stateLabel(state), stateLine(state, startsAt, endsAt),
                about(poll, startsAt, endsAt), poll.getMaxChoices(),
                voters, shown, options, voted, viewerId != null && permissions.read() && poll.isOpen(now) && !voted,
                author && !closed, locked, author && poll.isOpen(now), (author && !locked) || permissions.manage());
    }

    /** The poll's values for its edit form; only its author while it is not over. */
    @Transactional(readOnly = true)
    public PollEditing editing(Board board, Long articleId, Long memberId) {
        BoardAccess.require(articles.head(board, articleId).isWrittenBy(memberId), "직접 만든 투표만 수정할 수 있습니다.");
        var poll = polls.findByArticleId(articleId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "투표를 찾을 수 없습니다."));
        if (poll.isClosed(Instant.now())) {
            throw new BusinessException(HttpStatus.CONFLICT, "마감된 투표는 수정할 수 없습니다.");
        }
        var form = new PollForm(poll.getTitle(), displayTime.toInput(poll.getStartsAt()),
                displayTime.toInput(poll.getEndsAt()), poll.getOptions().stream().map(PollOption::getLabel).toList(),
                poll.getMaxChoices(), poll.getResultVisibility());
        form.setShown(form.mark());
        return new PollEditing(form, votes.existsByPollId(poll.getId()));
    }

    /** Checks that the member may make a poll on the post (the form page); the save checks again. */
    @Transactional(readOnly = true)
    public void requireNew(Board board, Long articleId, Long memberId) {
        if (!board.allowsPolls()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 게시판은 투표를 쓰지 않습니다.");
        }
        BoardAccess.require(articles.head(board, articleId).isWrittenBy(memberId), "직접 쓴 글에만 투표를 만들 수 있습니다.");
        if (polls.existsByArticleId(articleId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 글에는 이미 투표가 있습니다.");
        }
    }

    /** Whether the post has a poll. */
    @Transactional(readOnly = true)
    public boolean exists(Long articleId) {
        return polls.existsByArticleId(articleId);
    }

    private static PollView.Option option(PollOption option, boolean shown, Map<Long, Long> counts, long voters,
                                          Set<Long> mine) {
        long count = counts.getOrDefault(option.getId(), 0L);
        int percent = shown && voters > 0 ? (int) Math.round(count * 100.0 / voters) : 0;
        return new PollView.Option(option.getId(), option.getLabel(), shown ? count : null, percent,
                mine.contains(option.getId()));
    }

    private static String stateLabel(String state) {
        return switch (state) {
            case "CLOSED" -> "마감";
            case "OPEN" -> "진행 중";
            default -> "시작 전";
        };
    }

    /** What the poll's head says beside its title; a poll lasts a year at most, so a time needs no year. */
    private static String stateLine(String state, String startsAt, String endsAt) {
        return switch (state) {
            case "CLOSED" -> stateLabel(state);
            case "OPEN" -> endsAt.substring(5) + "까지";
            default -> startsAt.substring(5) + "부터";
        };
    }

    /** The explanation behind the poll's question mark, a line each. */
    private static String about(Poll poll, String startsAt, String endsAt) {
        int max = poll.getMaxChoices();
        return String.join("\n", startsAt + " ~ " + endsAt,
                max == 1 ? "하나만 고를 수 있습니다." : "최대 " + max + "개까지 고를 수 있습니다.",
                "무기명이고, 한 번 투표하면 바꿀 수 없습니다.",
                poll.getResultVisibility().description());
    }
}
