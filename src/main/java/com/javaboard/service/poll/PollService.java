package com.javaboard.service.poll;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.poll.Poll;
import com.javaboard.domain.poll.PollSettings;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.poll.PollForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.poll.PollRepository;
import com.javaboard.repository.poll.PollVoteRepository;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.PostPartEditTime;
import com.javaboard.service.settings.InputPeriods;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;

/**
 * Making and changing a post's poll. It is made with the post only (user decision 2026-12-29), on boards that allow
 * polls: {@link ArticleForm#getPoll} of a new post, in its transaction. Its author changes it:
 * everything for a while and until the first vote ({@link PostPartEditTime}), then only the end (later, or now to close it),
 * nothing once it ended.
 * The author deletes it while nobody voted; a board manager deletes it any time. Deleting the post deletes its poll,
 * but its author cannot while other members voted on it (like other members' comments). Not audited: the poll and its
 * votes are the record.
 */
@Service
public class PollService {

    /** How messages name the end. */
    private static final String END = "마감 일시";
    public static final Duration MAX_LENGTH = Duration.ofDays(366);

    private final PollRepository polls;
    private final PollVoteRepository votes;
    private final ArticleQueryService articles;
    private final InputPeriods periods;
    private final PostPartEditTime editTime;

    public PollService(PollRepository polls, PollVoteRepository votes, ArticleQueryService articles,
                       InputPeriods periods, PostPartEditTime editTime) {
        this.polls = polls;
        this.votes = votes;
        this.articles = articles;
        this.periods = periods;
        this.editTime = editTime;
    }

    /** A new post's poll; refused, the post is not written either. An edit's is not looked at. */
    @EventListener
    @Order(ArticleSavedEvent.AFTER_FIELDS)
    public void onArticleSaved(ArticleSavedEvent event) {
        var form = event.form().getPoll();
        if (!event.created() || form == null) {
            return;
        }
        requireAllowed(event.board()); // Said above the form, which has no place for a poll then.
        try {
            var options = options(form);
            var poll = new Poll(event.board().getId(), event.articleId(), settings(form, Instant.now()));
            poll.addOptions(options);
            polls.save(poll);
        } catch (BusinessException e) {
            throw new BusinessException(e.getStatus(), "poll." + e.getField(), e.getMessage());
        }
    }

    /** Refuses what a new post could not be written with, before it is (the poll's window on the post form). */
    public void check(Board board, PollForm form) {
        requireAllowed(board);
        options(form);
        settings(form, Instant.now());
    }

    private static void requireAllowed(Board board) {
        if (!board.allowsPolls()) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 게시판은 투표를 쓰지 않습니다.");
        }
    }

    /** Everything, or only the end ({@code endsAt}) once the time to change it is over. */
    @Transactional
    public void edit(Board board, Long articleId, Long memberId, PollForm form) {
        var poll = changeable(board, articleId, memberId);
        var now = Instant.now();
        if (editTime.over(poll.getCreatedAt(), votes.existsByPollId(poll.getId()), now)) {
            var end = periods.end(form.getEndsAt(), END);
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
        // The author closed it: nobody is told.
        poll.markCloseNoticed();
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
        var period = periods.fromNow(form.getStartsAt(), form.getEndsAt(), now, END);
        checkLength(period.startsAt(), period.endsAt());
        return new PollSettings(form.getTitle(), period.startsAt(), period.endsAt(), maxChoices(form),
                form.getResultVisibility());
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
