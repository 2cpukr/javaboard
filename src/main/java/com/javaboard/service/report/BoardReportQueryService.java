package com.javaboard.service.report;

import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.BoardReport;
import com.javaboard.domain.board.ReportStatus;
import com.javaboard.domain.board.ReportTarget;
import com.javaboard.dto.board.BoardAdminView;
import com.javaboard.dto.report.BoardReportView;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardReportRepository;
import com.javaboard.service.board.BoardAdminService;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.javaboard.dto.board.PostLinks;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The reports list for administrators (and for a board's managers, their board only), newest first, of all boards or
 * one and of one status or all: each with a link to what was reported
 * while it exists, its author and reporter, and how many reports the same post or comment has. A page costs a fixed
 * number of queries (boards, live posts, live comments, names, counts), never one per row.
 */
@Service
public class BoardReportQueryService {

    public static final String MENU = "reports";
    private static final String DELETED_BOARD = "(삭제된 게시판)";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final BoardReportRepository reports;
    private final ArticleRepository articles;
    private final ArticleCommentRepository comments;
    private final BoardAdminService boards;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;

    public BoardReportQueryService(BoardReportRepository reports, ArticleRepository articles,
                                   ArticleCommentRepository comments, BoardAdminService boards, MemberDisplayNames names,
                                   DisplayTime displayTime, AdminListSettings listSettings) {
        this.reports = reports;
        this.articles = articles;
        this.comments = comments;
        this.boards = boards;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
    }

    /** All boards, for the board filter. */
    @Transactional(readOnly = true)
    public List<BoardAdminView> boards() {
        return boards.findAll();
    }

    /**
     * One page (1-based) of reports, of one board or all ({@code boardId} null), of one status or all ({@code status}
     * null).
     */
    @Transactional(readOnly = true)
    public Page<BoardReportView> page(Long boardId, ReportStatus status, int page) {
        var rows = reports.page(boardId, status,
                PageRequest.of(Math.max(page, 1) - 1, listSettings.pageSize(), NEWEST_FIRST));
        var list = rows.getContent();
        Map<Long, BoardAdminView> boardsById = boards().stream()
                .collect(Collectors.toMap(BoardAdminView::id, Function.identity()));
        Set<Long> liveArticles = new HashSet<>();
        articles.findAllById(ids(list, ReportTarget.ARTICLE)).forEach(article -> liveArticles.add(article.getId()));
        Set<Long> liveComments = new HashSet<>();
        comments.findAllById(ids(list, ReportTarget.COMMENT)).stream().filter(comment -> !comment.isDeleted())
                .map(ArticleComment::getId).forEach(liveComments::add);
        var people = names.of(list.stream().flatMap(report -> Stream.of(report.getReporterId(), report.getTargetAuthorId(),
                report.getHandledBy())).toList());
        var counts = new HashMap<String, Long>();
        if (!list.isEmpty()) {
            for (var row : reports.countByTargets(list.stream().map(BoardReport::getTargetId).distinct().toList())) {
                counts.put(row[0] + ":" + row[1], ((Number) row[2]).longValue());
            }
        }
        return rows.map(report -> {
            var board = boardsById.get(report.getBoardId());
            boolean live = report.getTargetType() == ReportTarget.ARTICLE
                    ? liveArticles.contains(report.getTargetId()) : liveComments.contains(report.getTargetId());
            return new BoardReportView(report.getId(), displayTime.format(report.getCreatedAt()),
                    board == null ? DELETED_BOARD : board.name(), report.getTargetType().label(),
                    live && board != null ? link(board.code(), report) : null, report.getTargetSummary(),
                    MemberDisplayNames.nameOf(people, report.getTargetAuthorId()),
                    MemberDisplayNames.nameOf(people, report.getReporterId()),
                    report.getReason() == null ? ReportReasons.OTHER : report.getReason(), report.getDetail(),
                    counts.getOrDefault(report.getTargetType() + ":" + report.getTargetId(), 1L),
                    report.getStatus().name(), report.getStatus().label(),
                    report.getHandledBy() == null ? null : MemberDisplayNames.nameOf(people, report.getHandledBy()),
                    report.getHandledAt() == null ? null : displayTime.format(report.getHandledAt()));
        });
    }

    /** How many reports of each status (every status, 0 included), of one board or all ({@code boardId} null). */
    @Transactional(readOnly = true)
    public Map<ReportStatus, Long> statusCounts(Long boardId) {
        var counts = new EnumMap<ReportStatus, Long>(ReportStatus.class);
        for (var status : ReportStatus.values()) {
            counts.put(status, 0L);
        }
        for (var row : reports.countByStatus(boardId)) {
            counts.put((ReportStatus) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    /** How many reports of a board nobody has handled yet (the link on the board for its managers). */
    @Transactional(readOnly = true)
    public long openCount(Long boardId) {
        return reports.countByBoardIdAndStatus(boardId, ReportStatus.OPEN);
    }

    private static List<Long> ids(List<BoardReport> reports, ReportTarget type) {
        return reports.stream().filter(report -> report.getTargetType() == type).map(BoardReport::getTargetId).distinct().toList();
    }

    private static String link(String boardCode, BoardReport report) {
        return report.getTargetType() == ReportTarget.COMMENT
                ? PostLinks.comment(boardCode, report.getArticleId(), report.getTargetId())
                : PostLinks.post(boardCode, report.getArticleId());
    }
}
