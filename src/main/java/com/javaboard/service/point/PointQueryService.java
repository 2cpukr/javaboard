package com.javaboard.service.point;

import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointHistory;
import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.dto.point.MemberPoints;
import com.javaboard.dto.point.PointFilter;
import com.javaboard.dto.point.PointHistoryView;
import com.javaboard.dto.point.PointTotals;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.point.PointHistoryRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.common.IdCounts;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.point.gift.GiftDescription;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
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
    private static final int MAX_KEPT_TOTALS = 1_000;
    /** The open ends of a period: before and after every entry. */
    private static final Instant BEGINNING = Instant.parse("2000-01-01T00:00:00Z");
    private static final Instant END = Instant.parse("9999-01-01T00:00:00Z");

    private final PointHistoryRepository histories;
    private final UserRepository users;
    private final MemberLookup members;
    private final BoardDirectory boards;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;
    private final RecentCache<EveryoneKey, Long> everyone;

    /** The admin list of everyone's entries, on one board or all (null), in a period (open ends null). */
    private record EveryoneKey(Long boardId, LocalDate from, LocalDate to) {
    }

    public PointQueryService(PointHistoryRepository histories, UserRepository users, MemberLookup members,
                             BoardDirectory boards, MemberDisplayNames names, DisplayTime displayTime, AdminListSettings listSettings,
                             @Value("${javaboard.admin.audit-total-cache-ttl:30s}") Duration totalCacheTtl) {
        this.everyone = new RecentCache<>(MAX_KEPT_TOTALS, totalCacheTtl);
        this.histories = histories;
        this.users = users;
        this.members = members;
        this.boards = boards;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
    }

    @Transactional(readOnly = true)
    public List<BoardEntry> boards() {
        return boards.all();
    }

    /**
     * The filter for a typed {@code nickname} (exact) or, without one, the member {@code memberId} (404 for no such
     * member; both empty = everyone), {@code boardId} (null = all boards) and the days {@code from} to {@code to} (either may be
     * {@code null}).
     */
    @Transactional(readOnly = true)
    public PointFilter filter(String nickname, Long memberId, Long boardId, LocalDate from, LocalDate to) {
        var name = nickname == null ? "" : nickname.strip();
        if (name.isEmpty() && memberId != null) {
            var member = users.findById(memberId)
                    .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
            return new PointFilter(name, names.masked(member), memberId, member.getPoints(), boardId, from, to);
        }
        var user = name.isEmpty() ? null : members.byNickname(name).orElse(null);
        return new PointFilter(name, null, user == null ? null : user.getId(), user == null ? null : user.getPoints(),
                boardId, from, to);
    }

    /**
     * One page (1-based) for administrators, newest first, always current. {@code entries} is how many there are in all
     * (page numbers), from {@link #totals} or {@link #entries}.
     */
    @Transactional(readOnly = true)
    public Page<PointHistoryView> adminPage(PointFilter filter, long entries, int page) {
        var request = PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
        if (filter.unknown()) {
            return Page.empty(request);
        }
        var rows = new PageImpl<>(histories.findNewest(filter.userId(), filter.boardId(), since(filter), until(filter), request),
                request, entries);
        var boardNames = boards.labels();
        var people = names.of(rows.getContent().stream().map(row -> row.getUser().getId()).distinct().toList());
        return rows.map(row -> view(row, names.shownNameOf(people, row.getUser().getId()),
                names.masks(people, row.getUser().getId()),
                MemberDisplayNames.knownNameOf(people, row.getUser().getId()) != null,
                GiftDescription.masked(row.getDescription()), boardNames::get));
    }

    /** Whose entry {@code id} is, whole; empty when there is no such entry. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return histories.findById(id).map(row -> LogPersonal.named(row.getUser().getId(),
                names.known(row.getUser().getId()), null));
    }

    /** How many entries one member has under the filter and the points given and taken in them, always current; {@code null} for everyone. */
    @Transactional(readOnly = true)
    public PointTotals totals(PointFilter filter) {
        if (filter.userId() == null) {
            return null;
        }
        var row = histories.totals(filter.userId(), filter.boardId(), since(filter), until(filter)).getFirst();
        return new PointTotals(((Number) row[0]).longValue(), ((Number) row[1]).longValue(), ((Number) row[2]).longValue());
    }

    /**
     * How many entries everyone has under the filter. Counted over the whole history, so kept for
     * {@code javaboard.admin.audit-total-cache-ttl} (30 s); it may lag that long.
     */
    @Transactional(readOnly = true)
    public long entries(PointFilter filter) {
        if (filter.unknown()) {
            return 0;
        }
        var key = new EveryoneKey(filter.boardId(), filter.from(), filter.to());
        return everyone.get(key).orElseGet(() -> {
            long counted = histories.countEntries(null, filter.boardId(), since(filter), until(filter));
            everyone.put(key, counted);
            return counted;
        });
    }

    private Instant since(PointFilter filter) {
        return filter.from() == null ? BEGINNING : displayTime.startOf(filter.from());
    }

    private Instant until(PointFilter filter) {
        return filter.to() == null ? END : displayTime.startOf(filter.to().plusDays(1));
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
            points.putAll(IdCounts.of(users.findPointsByIds(ids.subList(from, Math.min(ids.size(), from + IDS_AT_ONCE)))));
        }
        return points;
    }

    /** The member's own points and history page (1-based). */
    @Transactional(readOnly = true)
    public MemberPoints memberPage(Long userId, int page) {
        var user = users.findById(userId).orElseThrow();
        var rows = histories.findOf(userId, PageRequest.of(PageNavigation.index(page), MEMBER_PAGE_SIZE));
        if (rows.getTotalPages() > 0 && rows.getNumber() >= rows.getTotalPages()) {
            rows = histories.findOf(userId, PageRequest.of(rows.getTotalPages() - 1, MEMBER_PAGE_SIZE));
        }
        long soon = histories.expiringBefore(userId, Instant.now().plus(Duration.ofDays(SOON_DAYS)));
        return new MemberPoints(user.getPoints(), soon, SOON_DAYS, rows.map(row -> view(row, null, false, false, row.getDescription(), id -> null)));
    }

    private PointHistoryView view(PointHistory row, String member, boolean named, boolean undoable, String description,
                                  Function<Long, String> boardName) {
        var type = PointEntryType.valueOf(row.getEntryType());
        return new PointHistoryView(row.getId(), displayTime.format(row.getCreatedAt()), member, named,
                undoable && PointReason.ADMIN_GRANT.name().equals(row.getRefAction()) ? row.getUser().getId() : null,
                row.getBoardId() == null ? null : boardName.apply(row.getBoardId()), type.label(), description,
                row.getDeltaPoints(), row.getBalanceAfter(),
                row.getExpiresAt() == null || row.getRemainingPoints() == 0 ? null : displayTime.format(row.getExpiresAt()),
                row.getExpired());
    }
}
