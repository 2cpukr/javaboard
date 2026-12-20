package com.javaboard.service.poll;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.poll.Poll;
import com.javaboard.domain.poll.PollSettings;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.poll.PollForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.poll.PollRepository;
import com.javaboard.repository.poll.PollVoteRepository;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;

/**
 * Making and changing a post's poll. Only the post's author makes one (on boards that allow polls, one per post) and
 * changes it: everything until the first vote, then only the end (later, or now to close it), nothing once it ended.
 * The author deletes it while nobody voted; a board manager deletes it any time. Deleting the post deletes its poll,
 * but its author cannot while other members voted on it (like other members' comments). Not audited: the poll and its
 * votes are the record.
 */
@Service
public class PollService {

    public static final Duration MAX_LENGTH = Duration.ofDays(366);

    private final PollRepository polls;
    private final PollVoteRepository votes;
    private final ArticleQueryService articles;
    private final DisplayTime displayTime;
    private final PollCloseNotices closeNotices;

    public PollService(PollRepository polls, PollVoteRepository votes, ArticleQueryService articles,
                       DisplayTime displayTime, PollCloseNotices closeNotices) {
        this.closeNotices = closeNotices;
        this.polls = polls;
        this.votes = votes;
        this.articles = articles;
        this.displayTime = displayTime;
    }

    @Transactional
    public void create(Board board, Long articleId, Long memberId, PollForm form) {
        if (!board.allowsPolls()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 게시판은 투표를 쓰지 않습니다.");
        }
        authorsPost(board, articleId, memberId, "직접 쓴 글에만 투표를 만들 수 있습니다.");
        if (polls.existsByArticleId(articleId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 글에는 이미 투표가 있습니다.");
        }
        var options = options(form);
        var poll = new Poll(board.getId(), articleId, settings(form, Instant.now()));
        poll.addOptions(options);
        polls.saveAndFlush(poll);
    }

    /** Everything until the first vote; afterwards only the end ({@code endsAt}). */
    @Transactional
    public void edit(Board board, Long articleId, Long memberId, PollForm form) {
        var poll = changeable(board, articleId, memberId);
        var now = Instant.now();
        if (votes.existsByPollId(poll.getId())) {
            var end = end(form.getEndsAt());
            if (!end.isAfter(now)) {
                throw new BusinessException(HttpStatus.CONFLICT, "endsAt",
                        "마감 일시는 지금 이후여야 합니다. 바로 마감하려면 \"지금 마감\"을 누르세요.");
            }
            checkLength(poll.getStartsAt(), end);
            poll.moveEnd(end);
            return;
        }
        var options = options(form);
        poll.change(settings(form, now));
        poll.clearOptions();
        polls.flush();
        poll.addOptions(options);
    }

    /** Ends a running poll now. */
    @Transactional
    public void close(Board board, Long articleId, Long memberId) {
        var poll = changeable(board, articleId, memberId);
        var now = Instant.now();
        if (!poll.hasStarted(now)) {
            throw new BusinessException(HttpStatus.CONFLICT, "아직 시작하지 않은 투표입니다. 필요 없으면 삭제하세요.");
        }
        poll.moveEnd(now);
        closeNotices.notice(poll, memberId);
    }

    @Transactional
    public void delete(Board board, Long articleId, Long memberId, BoardPermissions permissions) {
        var article = articles.head(board, articleId);
        boolean own = article.isWrittenBy(memberId);
        BoardAccess.require(own || permissions.manage(), "직접 만든 투표만 삭제할 수 있습니다.");
        var poll = find(articleId);
        if (!permissions.manage() && votes.existsByPollId(poll.getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "참여한 회원이 있는 투표는 삭제할 수 없습니다. 마감만 할 수 있습니다.");
        }
        remove(poll);
    }

    /** A deleted post takes its poll; its author may not delete it while other members voted. */
    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        polls.findByArticleId(event.articleId()).ifPresent(poll -> {
            if (event.byAuthor() && votes.existsByPollIdAndUserIdNot(poll.getId(), event.memberId())) {
                throw new BusinessException(HttpStatus.CONFLICT, "다른 회원이 참여한 투표가 있는 글은 삭제할 수 없습니다.");
            }
            remove(poll);
        });
    }

    private void remove(Poll poll) {
        votes.deleteChoicesOf(poll.getId());
        votes.deleteVotesOf(poll.getId());
        polls.delete(poll);
        polls.flush();
    }

    private Poll changeable(Board board, Long articleId, Long memberId) {
        authorsPost(board, articleId, memberId, "직접 만든 투표만 수정할 수 있습니다.");
        var poll = find(articleId);
        if (poll.isClosed(Instant.now())) {
            throw new BusinessException(HttpStatus.CONFLICT, "마감된 투표는 수정할 수 없습니다.");
        }
        return poll;
    }

    private void authorsPost(Board board, Long articleId, Long memberId, String refusal) {
        BoardAccess.require(articles.head(board, articleId).isWrittenBy(memberId), refusal);
    }

    private Poll find(Long articleId) {
        return polls.findByArticleId(articleId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "투표를 찾을 수 없습니다."));
    }

    /** The form's values checked; an empty or past start means now. */
    private PollSettings settings(PollForm form, Instant now) {
        var start = form.getStartsAt() == null || form.getStartsAt().isBlank() ? now
                : displayTime.fromInput(form.getStartsAt()).orElseThrow(() ->
                        new BusinessException(HttpStatus.CONFLICT, "startsAt", "시작 일시를 올바르게 입력하세요."));
        if (start.isBefore(now)) {
            start = now;
        }
        var end = end(form.getEndsAt());
        if (!end.isAfter(start)) {
            throw new BusinessException(HttpStatus.CONFLICT, "endsAt", "마감 일시는 시작 일시(비우면 지금) 이후여야 합니다.");
        }
        checkLength(start, end);
        return new PollSettings(form.getTitle(), start, end, maxChoices(form), form.getResultVisibility());
    }

    private Instant end(String value) {
        return displayTime.fromInput(value).orElseThrow(() ->
                new BusinessException(HttpStatus.CONFLICT, "endsAt", "마감 일시를 입력하세요."));
    }

    private static void checkLength(Instant start, Instant end) {
        if (end.isAfter(start.plus(MAX_LENGTH))) {
            throw new BusinessException(HttpStatus.CONFLICT, "endsAt", "투표 기간은 1년을 넘을 수 없습니다.");
        }
    }

    private static List<String> options(PollForm form) {
        var options = form.filledOptions();
        if (options.size() < PollForm.MIN_OPTIONS || options.size() > PollForm.MAX_OPTIONS) {
            throw new BusinessException(HttpStatus.CONFLICT, "options",
                    "투표 항목은 " + PollForm.MIN_OPTIONS + "~" + PollForm.MAX_OPTIONS + "개를 입력하세요.");
        }
        if (new HashSet<>(options).size() != options.size()) {
            throw new BusinessException(HttpStatus.CONFLICT, "options", "같은 투표 항목을 두 번 넣을 수 없습니다.");
        }
        return options;
    }

    private static int maxChoices(PollForm form) {
        if (!form.isMultiple()) {
            return 1;
        }
        int count = form.filledOptions().size();
        var max = form.getMaxChoices();
        if (max == null || max < 2 || max > count) {
            throw new BusinessException(HttpStatus.CONFLICT, "maxChoices",
                    "여러 개 선택은 2개부터 항목 수(" + count + "개)까지 정할 수 있습니다.");
        }
        return max;
    }
}
