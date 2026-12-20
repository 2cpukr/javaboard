package com.javaboard.service.point;

import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointHistory;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.dto.point.MemberPoints;
import com.javaboard.dto.point.PointFilter;
import com.javaboard.dto.point.PointHistoryView;
import com.javaboard.dto.point.PointTotals;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.point.PointHistoryRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Point histories: the admin list (of everyone, one member and/or one board) and a member's own page. */
@Service
public class PointQueryService {

    public static final String MENU = "points";
    private static final int IDS_AT_ONCE = 1000;
    static final int MEMBER_PAGE_SIZE = 20;
    static final int SOON_DAYS = 30;

    private final PointHistoryRepository histories;
    private final UserRepository users;
    private final BoardDirectory boards;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;

    public PointQueryService(PointHistoryRepository histories, UserRepository users, BoardDirectory boards,
                             MemberDisplayNames names, DisplayTime displayTime, AdminListSettings listSettings) {
        this.histories = histories;
        this.users = users;
        this.boards = boards;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
    }

    @Transactional(readOnly = true)
    public List<BoardEntry> boards() {
        return boards.all();
    }

    /** The username of a member by id, for the member screen's "포인트" link (read only when it is followed). */
    @Transactional(readOnly = true)
    public Optional<String> usernameOf(Long userId) {
        return users.findUsernameById(userId);
    }

    /** The filter for {@code username} (exact; blank = everyone) and {@code boardId} (null = all boards). */
    @Transactional(readOnly = true)
    public PointFilter filter(String username, Long boardId) {
        var name = username == null ? "" : username.strip();
        var user = name.isEmpty() ? null : users.findByUsername(name).orElse(null);
        return new PointFilter(name, user == null ? null : user.getId(), user == null ? null : user.getPoints(), boardId);
    }

    /** One page (1-based) for administrators, newest first. */
    @Transactional(readOnly = true)
    public Page<PointHistoryView> adminPage(PointFilter filter, int page) {
        var request = PageRequest.of(Math.max(page, 1) - 1, listSettings.pageSize());
        if (filter.unknown()) {
            return Page.empty(request);
        }
        var rows = histories.search(filter.userId(), filter.boardId(), request);
        var boardNames = boards.labels();
        var people = names.of(rows.getContent().stream().map(row -> row.getUser().getId()).distinct().toList());
        return rows.map(row -> view(row, MemberDisplayNames.nameOf(people, row.getUser().getId()), boardNames::get));
    }

    @Transactional(readOnly = true)
    public PointTotals totals(PointFilter filter) {
        if (filter.unknown()) {
            return new PointTotals(0, 0);
        }
        var totals = histories.totals(filter.userId(), filter.boardId()).getFirst();
        return new PointTotals(((Number) totals[0]).longValue(), ((Number) totals[1]).longValue());
    }

    /** The member's points, or empty once they are gone. */
    @Transactional(readOnly = true)
    public Optional<Long> balance(Long userId) {
        return users.findPointsById(userId);
    }

    /** Several members' points by id, in one query per {@value #IDS_AT_ONCE} members; gone members are left out. */
    @Transactional(readOnly = true)
    public java.util.Map<Long, Long> balances(java.util.Collection<Long> userIds) {
        var ids = List.copyOf(userIds);
        var points = new java.util.HashMap<Long, Long>();
        for (int from = 0; from < ids.size(); from += IDS_AT_ONCE) {
            for (var row : users.findPointsByIds(ids.subList(from, Math.min(ids.size(), from + IDS_AT_ONCE)))) {
                points.put((Long) row[0], (Long) row[1]);
            }
        }
        return points;
    }

    /** The member's own points and history page (1-based). */
    @Transactional(readOnly = true)
    public MemberPoints memberPage(Long userId, int page) {
        var user = users.findById(userId).orElseThrow();
        var rows = histories.search(userId, null, PageRequest.of(Math.max(page, 1) - 1, MEMBER_PAGE_SIZE));
        if (rows.getTotalPages() > 0 && rows.getNumber() >= rows.getTotalPages()) {
            rows = histories.search(userId, null, PageRequest.of(rows.getTotalPages() - 1, MEMBER_PAGE_SIZE));
        }
        long soon = histories.expiringBefore(userId, Instant.now().plus(Duration.ofDays(SOON_DAYS)));
        return new MemberPoints(user.getPoints(), soon, SOON_DAYS, rows.map(row -> view(row, null, id -> null)));
    }

    private PointHistoryView view(PointHistory row, String member, Function<Long, String> boardName) {
        var type = PointEntryType.valueOf(row.getEntryType());
        return new PointHistoryView(row.getId(), displayTime.format(row.getCreatedAt()), member,
                row.getBoardId() == null ? null : boardName.apply(row.getBoardId()), type.label(), row.getDescription(),
                row.getDeltaPoints(), row.getBalanceAfter(),
                row.getExpiresAt() == null || row.getRemainingPoints() == 0 ? null : displayTime.format(row.getExpiresAt()),
                row.getExpired());
    }
}
