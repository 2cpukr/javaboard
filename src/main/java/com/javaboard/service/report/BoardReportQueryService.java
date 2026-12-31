package com.javaboard.service.report;

import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.dto.report.ReportedTargetView;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.common.IdCounts;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.javaboard.dto.board.PostLinks;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The reports list for administrators (and for a board's managers, their board only): each reported post, comment or
 * received message once, by its newest report, newest first, of all boards or one (all boards include messages) and of
 * one status or all, with a link to it while it exists, its author, who reported it and why. A page costs a fixed
 * number of queries (the targets, their reports, live posts, live comments, names), never one per row.
 */
@Service
public class BoardReportQueryService {

    public static final String MENU = "reports";
    private static final String DELETED_BOARD = "(삭제된 게시판)";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    /** The most reporters listed for one target, and the most reports read for a page. */
    static final int MOST_REPORTERS = 50;
    static final int MOST_REPORTS = 1000;

    private final BoardReportRepository reports;
    private final ArticleRepository articles;
    private final ArticleCommentRepository comments;
    private final BoardDirectory boards;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;
    private final List<ReportedKind> kinds;
    private final ReportedAuthors authors;

    public BoardReportQueryService(BoardReportRepository reports, ArticleRepository articles,
                                   ArticleCommentRepository comments, BoardDirectory boards, MemberDisplayNames names,
                                   DisplayTime displayTime, AdminListSettings listSettings, List<ReportedKind> kinds,
                                   ReportedAuthors authors) {
        this.authors = authors;
        this.reports = reports;
        this.articles = articles;
        this.comments = comments;
        this.boards = boards;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
        this.kinds = kinds;
    }

    /** All boards, for the board filter. */
    @Transactional(readOnly = true)
    public List<BoardEntry> boards() {
        return boards.all();
    }

    /** The boards whose posts and comments may be reported, in display order. */
    public List<BoardEntry> reportingBoards() {
        return boards.all().stream().filter(BoardEntry::reports).toList();
    }

    /** The boards whose new posts an AI looks at for advertisements, in display order. */
    public List<BoardEntry> adCheckedBoards() {
        return boards.all().stream().filter(BoardEntry::findsAds).toList();
    }

    /**
     * One page (1-based) of what was reported, of one board or all ({@code boardId} null), of one status or all
     * ({@code status} null).
     */
    @Transactional(readOnly = true)
    public Page<ReportedTargetView> page(Long boardId, ReportStatus status, int page) {
        var rows = reports.targets(boardId, status,
                PageRequest.of(PageNavigation.index(page), listSettings.pageSize(), NEWEST_FIRST));
        var list = rows.getContent();
        if (list.isEmpty()) {
            return rows.map(report -> null);
        }
        Map<Long, BoardEntry> boardsById = boards().stream()
                .collect(Collectors.toMap(BoardEntry::id, Function.identity()));
        // Only whether each target is still there: ids, not the posts' and comments' text.
        Set<Long> liveArticles = new HashSet<>(articles.findExistingIds(ids(list, ReportTarget.ARTICLE)));
        Set<Long> liveComments = new HashSet<>(comments.findLiveIds(ids(list, ReportTarget.COMMENT)));
        var places = new EnumMap<ReportTarget, Map<Long, ReportedKind.Place>>(ReportTarget.class);
        for (var kind : kinds) {
            var ids = ids(list, kind.target());
            places.put(kind.target(), ids.isEmpty() ? Map.of() : kind.places(ids));
        }
        var targetIds = list.stream().map(BoardReport::getTargetId).distinct().toList();
        var read = reports.findOfTargets(targetIds, Limit.of(MOST_REPORTS));
        var all = read.stream().collect(Collectors.groupingBy(BoardReportQueryService::target));
        var counts = counts(read, targetIds);
        var people = names.of(Stream.concat(list.stream().flatMap(report -> Stream.of(report.getReporterId(),
                report.getTargetAuthorId(), report.getHandledBy())), read.stream().map(BoardReport::getReporterId)).toList());
        var members = authors.of(list.stream().map(BoardReport::getTargetAuthorId).filter(Objects::nonNull).distinct().toList());
        return rows.map(report -> {
            var board = boardsById.get(report.getBoardId());
            boolean live = report.getTargetType() == ReportTarget.ARTICLE
                    ? liveArticles.contains(report.getTargetId()) : liveComments.contains(report.getTargetId());
            var target = target(report);
            var type = report.getTargetType();
            boolean ofBoard = !places.containsKey(type);
            var place = ofBoard ? null : places.get(type).get(report.getTargetId());
            return new ReportedTargetView(report.getId(), displayTime.format(report.getCreatedAt()),
                    !ofBoard ? type.label() : type == ReportTarget.MESSAGE ? null : board == null ? DELETED_BOARD : board.name(),
                    ofBoard ? type.label() : place == null ? null : place.label(),
                    place != null ? place.link() : live && board != null ? link(board.code(), report) : null, report.getTargetSummary(),
                    MemberDisplayNames.nameOf(people, report.getTargetAuthorId()), report.getTargetAuthorId(),
                    report.getTargetAuthorId() == null ? null : members.get(report.getTargetAuthorId()), counts.get(target), reasons(all.getOrDefault(target, List.of(report)), people), report.getStatus(),
                    place != null && place.standing(),
                    place != null && place.standing() ? place.closed() : null, ofBoard,
                    report.getHandledBy() == null ? null : MemberDisplayNames.nameOf(people, report.getHandledBy()),
                    report.getHandledAt() == null ? null : displayTime.format(report.getHandledAt()));
        });
    }

    /** What a report is about, as one key. */
    private static String target(BoardReport report) {
        return report.getTargetType() + ":" + report.getTargetId();
    }

    /** How many reports each target has: of those read, or asked for when there are more than were read. */
    private Map<String, Long> counts(List<BoardReport> read, List<Long> targetIds) {
        if (read.size() < MOST_REPORTS) {
            return read.stream().collect(Collectors.groupingBy(BoardReportQueryService::target, Collectors.counting()));
        }
        var counts = new HashMap<String, Long>();
        for (var row : reports.countByTargets(targetIds)) {
            counts.put(row[0] + ":" + row[1], ((Number) row[2]).longValue());
        }
        return counts;
    }

    /** Each reason with what was typed once, in the order the reports are in, with the members who gave it. */
    private static List<ReportedTargetView.Reason> reasons(List<BoardReport> reports, Map<Long, String> people) {
        var reasons = new LinkedHashMap<List<String>, ReportedTargetView.Reason>();
        reports.stream().limit(MOST_REPORTERS).forEach(report -> reasons.computeIfAbsent(
                Arrays.asList(report.getReason(), report.getDetail()), said -> new ReportedTargetView.Reason(
                        reason(report), report.getDetail(), report.getObjectedAt() != null, new ArrayList<>())).reporters().add(new ReportedTargetView.Reporter(report.getId(),
                                report.isByAi() ? "AI" : MemberDisplayNames.nameOf(people, report.getReporterId()),
                                report.isFalseReport(), report.isByAi())));
        return List.copyOf(reasons.values());
    }

    private static String reason(BoardReport report) {
        return report.getReason() != null ? report.getReason()
                : report.getTargetType() == ReportTarget.VOTE ? "-" : ReportReasons.OTHER;
    }

    /** How many posts, comments and messages are of each status (every status, 0 included), of one board or all ({@code boardId} null). */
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

    /** How many posts and comments of a board have a report nobody has handled (the link on the board for its managers). */
    @Transactional(readOnly = true)
    public long openCount(Long boardId) {
        return reports.countOpen(boardId);
    }

    /** {@link #openCount} of every board by its id, and of messages under {@code null}; boards without any are left out. */
    @Transactional(readOnly = true)
    public Map<Long, Long> openCounts() {
        return IdCounts.of(reports.countOpenByBoard());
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
