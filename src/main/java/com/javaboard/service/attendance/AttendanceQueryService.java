package com.javaboard.service.attendance;

import com.javaboard.domain.attendance.AttendanceCheck;
import com.javaboard.dto.attendance.AttendancePage;
import com.javaboard.repository.attendance.AttendanceCheckRepository;
import com.javaboard.service.member.MemberDisplayNames;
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
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AttendanceGames games;
    private final AttendanceLimits limits;

    public AttendanceQueryService(AttendanceCheckRepository checks, AttendanceSettings settings,
                                  AttendanceService attendance, MemberDisplayNames names, DisplayTime displayTime,
                                  AttendanceGames games, AttendanceLimits limits) {
        this.checks = checks;
        this.settings = settings;
        this.attendance = attendance;
        this.names = names;
        this.displayTime = displayTime;
        this.games = games;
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
        var game = games.current();
        return new AttendancePage(calendar(userId, shown, today), attend, limits.pointsOn(),
                new AttendancePage.Game(game.key(), game.template(), game.view()), greetings(userId, listed, page),
                game.ranksByRuns() ? runs(today, game) : ranking(today, game), today(today, game),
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

    private AttendancePage.Today today(LocalDate today, AttendanceGame game) {
        long members = checks.countByCheckDateAndDeletedAtIsNull(today);
        if (!game.summarizesResults()) {
            return new AttendancePage.Today(members, null);
        }
        var results = new java.util.LinkedHashMap<String, Long>();
        for (var row : checks.gameResults(today, game.key())) {
            results.put((String) row[0], ((Number) row[1]).longValue());
        }
        return new AttendancePage.Today(members, game.summary(results));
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

    private AttendancePage.Result result(AttendanceCheck check) {
        if (check == null) {
            return null;
        }
        var game = games.of(check.getGame());
        return new AttendancePage.Result(check.getPoints(), check.isDeleted(), game.template(), game.resultView(check));
    }

    private org.springframework.data.domain.Page<AttendancePage.Greeting> greetings(Long userId, LocalDate day, int page) {
        var rows = checks.findByCheckDateAndDeletedAtIsNullOrderByArrivalRankAsc(day,
                PageRequest.of(Math.max(page, 1) - 1, settings.pageSize()));
        var authors = names.authors(rows.map(check -> check.getUser().getId()).toSet());
        return rows.map(check -> {
            var author = MemberDisplayNames.Author.of(authors, check.getUser().getId());
            var game = games.of(check.getGame());
            return new AttendancePage.Greeting(check.getId(), author.name(), author.level(), check.getGreeting(),
                    check.getPoints(), game.key(), game.rowNote(check), game.rowBadge(check), check.getArrivalRank(),
                    displayTime.formatShort(check.getCreatedAt()), check.getUser().getId().equals(userId));
        });
    }

    /** The week's hall of fame of a game ranking runs: each member's longest run of one result, longest first. */
    private AttendancePage.Ranking runs(LocalDate today, AttendanceGame game) {
        var monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var sunday = monday.plusDays(6);
        var best = new java.util.LinkedHashMap<Long, Object[]>();
        for (var row : checks.runs(monday, sunday, game.key(), PageRequest.of(0, RUN_ROWS))) {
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
                    game.runLabel(days, (String) row[2])));
        }
        return new AttendancePage.Ranking(monday.format(DAY) + " ~ " + sunday.format(DAY), ranks, game.rankingNote());
    }

    private AttendancePage.Ranking ranking(LocalDate today, AttendanceGame game) {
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
        return new AttendancePage.Ranking(monday.format(DAY) + " ~ " + sunday.format(DAY), ranks, game.rankingNote());
    }
}
