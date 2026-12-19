package com.javaboard.service.poll;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.dto.poll.PollAdminView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.poll.PollRepository;
import com.javaboard.repository.poll.PollRow;
import com.javaboard.repository.poll.PollVoteRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.ManagedBoards;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 투표 모아 보기 (admin menu {@value #MENU}): the polls of every board for a top administrator, and of the boards
 * they manage for other administrators ({@link ManagedBoards}), newest first, with their results. Results are counts
 * only, as on the post: nobody sees who chose what.
 */
@Service
public class PollAdminService {

    public static final String MENU = "polls";

    /** Which polls the list shows. */
    public enum State {
        ALL("전체"), OPEN("진행 중"), CLOSED("마감");

        private final String label;

        State(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final PollRepository polls;
    private final PollVoteRepository votes;
    private final ArticleSummaryRepository articles;
    private final BoardDirectory boards;
    private final ManagedBoards managed;
    private final CurrentAdmin currentAdmin;
    private final AdminListSettings listSettings;
    private final DisplayTime displayTime;

    public PollAdminService(PollRepository polls, PollVoteRepository votes, ArticleSummaryRepository articles,
                            BoardDirectory boards, ManagedBoards managed, CurrentAdmin currentAdmin,
                            AdminListSettings listSettings, DisplayTime displayTime) {
        this.polls = polls;
        this.votes = votes;
        this.articles = articles;
        this.boards = boards;
        this.managed = managed;
        this.currentAdmin = currentAdmin;
        this.listSettings = listSettings;
        this.displayTime = displayTime;
    }

    /** The boards the signed-in administrator sees polls of, for the board filter. */
    @Transactional(readOnly = true)
    public List<BoardEntry> boards() {
        var reach = reach();
        return boards.all().stream().filter(board -> reach == null || reach.contains(board.id())).toList();
    }

    /** One page (1-based) of the polls the administrator may see, of one board or all ({@code boardId} null). */
    @Transactional(readOnly = true)
    public Page<PollAdminView> page(Long boardId, State state, int page) {
        var reach = reach();
        var now = Instant.now();
        var rows = polls.findAdminRows(reach == null, reach == null || reach.isEmpty() ? Set.of(-1L) : reach, boardId,
                state.name(), now, PageRequest.of(Math.max(page, 1) - 1, listSettings.pageSize()));
        var ids = rows.getContent().stream().map(PollRow::id).toList();
        var voters = new HashMap<Long, Long>();
        if (!ids.isEmpty()) {
            votes.countByPolls(ids).forEach(row -> voters.put((Long) row[0], (Long) row[1]));
        }
        var posts = posts(rows.getContent().stream().map(PollRow::articleId).toList());
        var boardsById = boards.all().stream().collect(Collectors.toMap(BoardEntry::id, Function.identity()));
        return rows.map(row -> view(row, posts, boardsById, voters.getOrDefault(row.id(), 0L), now));
    }

    /** A poll's results; 404 when there is none the administrator may see. */
    @Transactional(readOnly = true)
    public PollAdminView.Results results(Long id) {
        var poll = polls.findById(id).orElse(null);
        var reach = reach();
        if (poll == null || (reach != null && !reach.contains(poll.getBoardId()))) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "투표를 찾을 수 없습니다.");
        }
        long voters = votes.countByPollId(id);
        var counts = new HashMap<Long, Long>();
        votes.countByOption(id).forEach(row -> counts.put((Long) row[0], (Long) row[1]));
        var options = poll.getOptions().stream().map(option -> {
            long count = counts.getOrDefault(option.getId(), 0L);
            return new PollAdminView.Option(option.getLabel(), count,
                    voters == 0 ? 0 : (int) Math.round(count * 100.0 / voters));
        }).toList();
        var row = new PollRow(poll.getId(), poll.getArticleId(), poll.getBoardId(), poll.getTitle(), poll.getStartsAt(),
                poll.getEndsAt(), poll.getMaxChoices());
        var boardsById = boards.all().stream().collect(Collectors.toMap(BoardEntry::id, Function.identity()));
        return new PollAdminView.Results(view(row, posts(List.of(poll.getArticleId())), boardsById, voters, Instant.now()),
                poll.getResultVisibility().label(), options);
    }

    /** The boards of the signed-in administrator; {@code null} for every board. */
    private Set<Long> reach() {
        return managed.of(currentAdmin.require().getUser().getId());
    }

    private Map<Long, ArticleSummary> posts(List<Long> ids) {
        return articles.findAllById(ids).stream().collect(Collectors.toMap(ArticleSummary::getId, Function.identity()));
    }

    private PollAdminView view(PollRow row, Map<Long, ArticleSummary> posts, Map<Long, BoardEntry> boardsById,
                               long voters, Instant now) {
        var post = posts.get(row.articleId());
        var board = boardsById.get(row.boardId());
        String link = post == null || board == null ? null : "/boards/" + board.code() + "/" + post.getId();
        return new PollAdminView(row.id(), board == null ? "-" : board.groupName() + " › " + board.name(),
                post == null ? "-" : post.getTitle(), link, row.title(), displayTime.formatMinutes(row.startsAt()),
                displayTime.formatMinutes(row.endsAt()), row.endsAt().isAfter(now), row.maxChoices(), voters);
    }
}
