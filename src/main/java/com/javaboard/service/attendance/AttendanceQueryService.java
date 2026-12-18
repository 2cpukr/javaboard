package com.javaboard.service.attendance;

import com.javaboard.domain.attendance.AttendanceCheck;
import com.javaboard.domain.attendance.RpsResult;
import com.javaboard.dto.attendance.AttendancePage;
import com.javaboard.repository.attendance.AttendanceCheckRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * What the attendance page shows: the month's calendar (weeks from Sunday) with the member's attended days, today's
 * state, the greetings newest first and this week's ranking (Monday to Sunday, storage time zone): attendance points,
 * then days attended, then who came first. Deleted greetings are not attendance anywhere here.
 */
@Service
@Transactional(readOnly = true)
public class AttendanceQueryService {

    public static final int RANKING_SIZE = 10;
    /** Rows read for the week's runs: enough for ten members even when some have several long runs. */
    private static final int RUN_ROWS = 200;
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("M/d");

    private final AttendanceCheckRepository checks;
    private final AttendanceSettings settings;
    private final AttendanceService attendance;
    private final PointSettings pointSettings;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AttendanceRpsRules rps;
    private final AttendanceRpsSettings rpsSettings;
    private final AttendanceLimits limits;

    public AttendanceQueryService(AttendanceCheckRepository checks, AttendanceSettings settings,
                                  AttendanceService attendance, PointSettings pointSettings, MemberDisplayNames names,
                                  DisplayTime displayTime, AttendanceRpsRules rps, AttendanceRpsSettings rpsSettings,
                                  AttendanceLimits limits) {
        this.checks = checks;
        this.settings = settings;
        this.attendance = attendance;
        this.pointSettings = pointSettings;
        this.names = names;
        this.displayTime = displayTime;
        this.rps = rps;
        this.rpsSettings = rpsSettings;
        this.limits = limits;
    }

    public boolean enabled() {
        return settings.enabled();
    }

    /**
     * The page for a signed-in account ({@code userId}, administrators too; null for visitors) on a month
     * (null or unreadable = this month), the day whose attendance the list shows (null, unreadable or later than
     * today = today) and a page of that list.
     */
    public AttendancePage page(Long userId, String month, String date, int page) {
        var today = attendance.today();
        var shown = month(month).orElse(YearMonth.from(today));
        var listed = day(date).filter(day -> !day.isAfter(today)).orElse(today);
        var mine = userId == null ? null : checks.findByUser_IdAndCheckDate(userId, today).orElse(null);
        var attend = userId == null ? null : new AttendancePage.Attend(mine == null, result(mine));
        boolean playing = rps.on();
        var game = playing ? new AttendancePage.Rps(rps.ruleLines(), rpsSettings.phrases(), rpsSettings.minLength(),
                rpsSettings.maxLength()) : null;
        return new AttendancePage(calendar(userId, shown, today), attend, rules(), greetings(userId, listed, page),
                playing ? runs(today) : ranking(today), game, today(today, playing),
                listed.getMonthValue() + "월 " + listed.getDayOfMonth() + "일", listed.toString(), limits.open());
    }

    /** The page with this month, today's list and its first page. */
    public AttendancePage page(Long userId, String month, int page) {
        return page(userId, month, null, page);
    }

    private static java.util.Optional<YearMonth> month(String value) {
        try {
            return value == null || value.isBlank() ? java.util.Optional.empty()
                    : java.util.Optional.of(YearMonth.parse(value, MONTH));
        } catch (java.time.format.DateTimeParseException e) {
            return java.util.Optional.empty();
        }
    }

    private static java.util.Optional<LocalDate> day(String value) {
        try {
            return value == null || value.isBlank() ? java.util.Optional.empty() : java.util.Optional.of(LocalDate.parse(value));
        } catch (java.time.format.DateTimeParseException e) {
            return java.util.Optional.empty();
        }
    }

    private AttendancePage.Today today(LocalDate today, boolean playing) {
        long members = checks.countByCheckDateAndDeletedAtIsNull(today);
        long wins = 0;
        long draws = 0;
        long losses = 0;
        if (playing) {
            for (var row : checks.rpsResults(today)) {
                long count = ((Number) row[1]).longValue();
                switch ((RpsResult) row[0]) {
                    case WIN -> wins = count;
                    case DRAW -> draws = count;
                    case LOSE -> losses = count;
                }
            }
        }
        return new AttendancePage.Today(members, wins, draws, losses);
    }

    private AttendancePage.Calendar calendar(Long userId, YearMonth month, LocalDate today) {
        var attended = userId == null ? new HashSet<LocalDate>()
                : new HashSet<>(checks.findDays(userId, month.atDay(1), month.atEndOfMonth()));
        var weeks = new ArrayList<List<AttendancePage.Day>>();
        var week = new ArrayList<AttendancePage.Day>();
        int leading = month.atDay(1).getDayOfWeek().getValue() % 7;
        for (int i = 0; i < leading; i++) {
            week.add(new AttendancePage.Day(0, false, false, null));
        }
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            var date = month.atDay(day);
            week.add(new AttendancePage.Day(day, attended.contains(date), date.equals(today),
                    date.isAfter(today) ? null : date.toString()));
            if (week.size() == 7) {
                weeks.add(week);
                week = new ArrayList<>();
            }
        }
        if (!week.isEmpty()) {
            while (week.size() < 7) {
                week.add(new AttendancePage.Day(0, false, false, null));
            }
            weeks.add(week);
        }
        var next = month.plusMonths(1);
        return new AttendancePage.Calendar(month.getYear() + "년 " + month.getMonthValue() + "월",
                month.minusMonths(1).format(MONTH), next.isAfter(YearMonth.from(today)) ? null : next.format(MONTH),
                weeks);
    }

    private static AttendancePage.Result result(AttendanceCheck check) {
        return check == null ? null : new AttendancePage.Result(check.getTypedLength(), check.getDrawnLength(),
                check.getTypedLength() == check.getDrawnLength(), check.getRandomPoints(), check.getMultiplier(),
                check.getArrivalRank(), check.getArrivalBonus(), check.getStreakDays(), check.getStreakBonus(),
                check.getPoints(), check.isDeleted(), check.getRpsHand(), check.getRpsServer(), check.getRpsResult());
    }

    private AttendancePage.Rules rules() {
        return new AttendancePage.Rules(settings.greetingLength(), settings.minPoints(), settings.maxPoints(),
                settings.multiplier(), settings.arrivalBonuses(), settings.streakDays(), settings.streakBonus(),
                pointSettings.enabled());
    }

    private org.springframework.data.domain.Page<AttendancePage.Greeting> greetings(Long userId, LocalDate day, int page) {
        var rows = checks.findByCheckDateAndDeletedAtIsNullOrderByArrivalRankAsc(day,
                PageRequest.of(Math.max(page, 1) - 1, settings.pageSize()));
        var authors = names.authors(rows.map(check -> check.getUser().getId()).toSet());
        return rows.map(check -> {
            var author = MemberDisplayNames.Author.of(authors, check.getUser().getId());
            return new AttendancePage.Greeting(check.getId(), author.name(), author.level(), check.getGreeting(),
                    check.getPoints(), check.getTypedLength() == check.getDrawnLength(), check.getMultiplier(),
                    check.getArrivalRank(), check.getStreakDays(), displayTime.formatShort(check.getCreatedAt()),
                    check.getUser().getId().equals(userId), check.getRpsHand(), check.getRpsServer(), check.getRpsResult());
        });
    }

    /** The week's hall of fame with rock-paper-scissors: each member's longest run of one result, longest first. */
    private AttendancePage.Ranking runs(LocalDate today) {
        var monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var sunday = monday.plusDays(6);
        var best = new java.util.LinkedHashMap<Long, Object[]>();
        for (var row : checks.rpsRuns(monday, sunday, PageRequest.of(0, RUN_ROWS))) {
            if (best.size() < RANKING_SIZE) {
                best.putIfAbsent((Long) row[0], row);
            }
        }
        var authors = names.authors(best.keySet());
        var ranks = new ArrayList<AttendancePage.Rank>();
        for (var row : best.values()) {
            var author = MemberDisplayNames.Author.of(authors, (Long) row[0]);
            int days = ((Number) row[1]).intValue();
            ranks.add(new AttendancePage.Rank(ranks.size() + 1, author.name(), author.level(), 0, days,
                    days + "연 " + ((RpsResult) row[2]).label()));
        }
        return new AttendancePage.Ranking(monday.format(DAY) + " ~ " + sunday.format(DAY), ranks);
    }

    private AttendancePage.Ranking ranking(LocalDate today) {
        var monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var sunday = monday.plusDays(6);
        var rows = checks.ranking(monday, sunday, PageRequest.of(0, RANKING_SIZE));
        var authors = names.authors(rows.stream().map(row -> (Long) row[0]).toList());
        var ranks = new ArrayList<AttendancePage.Rank>();
        for (var row : rows) {
            var author = MemberDisplayNames.Author.of(authors, (Long) row[0]);
            ranks.add(new AttendancePage.Rank(ranks.size() + 1, author.name(), author.level(),
                    ((Number) row[1]).longValue(), ((Number) row[2]).longValue(), null));
        }
        return new AttendancePage.Ranking(monday.format(DAY) + " ~ " + sunday.format(DAY), ranks);
    }
}
