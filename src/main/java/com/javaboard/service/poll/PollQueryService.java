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
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Reading a post's poll: the panel on the post (counts only when its result setting allows, anonymous) and the
 * values for its edit form. A panel costs a fixed number of queries.
 */
@Service
public class PollQueryService {

    private final PollRepository polls;
    private final PollVoteRepository votes;
    private final ArticleQueryService articles;
    private final DisplayTime displayTime;

    public PollQueryService(PollRepository polls, PollVoteRepository votes, ArticleQueryService articles,
                            DisplayTime displayTime) {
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
        long voters = votes.countByPollId(poll.getId());
        boolean closed = poll.isClosed(now);
        boolean shown = poll.getResultVisibility().shows(closed, voted);
        Map<Long, Long> counts = shown ? counts(poll) : Map.of();
        var options = poll.getOptions().stream().map(option -> option(option, shown, counts, voters, mine)).toList();
        var state = closed ? "CLOSED" : poll.hasStarted(now) ? "OPEN" : "UPCOMING";
        boolean locked = voters > 0;
        return new PollView(poll.getTitle(), displayTime.formatMinutes(poll.getStartsAt()),
                displayTime.formatMinutes(poll.getEndsAt()), state, stateLabel(state), method(poll.getMaxChoices()),
                poll.getMaxChoices(), poll.getResultVisibility().label(), visibilityNote(poll, closed, voted, shown),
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

    private Map<Long, Long> counts(Poll poll) {
        var counts = new HashMap<Long, Long>();
        for (var row : votes.countByOption(poll.getId())) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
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

    private static String method(int maxChoices) {
        return maxChoices == 1 ? "1개 선택" : "최대 " + maxChoices + "개 선택";
    }

    private static String visibilityNote(Poll poll, boolean closed, boolean voted, boolean shown) {
        if (shown) {
            return null;
        }
        return switch (poll.getResultVisibility()) {
            case AFTER_VOTE -> voted || closed ? null : "결과는 투표한 뒤에 볼 수 있습니다.";
            case AFTER_CLOSE -> "결과는 마감 후에 공개됩니다.";
            case ALWAYS -> null;
        };
    }
}
