package com.javaboard.service.attendance;

import com.javaboard.dto.attendance.AttendanceAdminView;
import com.javaboard.dto.attendance.AttendanceSettingsRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attendance.AttendanceCheckRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * The attendance admin screen (menu {@value #MENU}): its settings, saved through {@link SettingChanges} (audited by
 * key), and one day's attendance, deleted greetings too.
 */
@Service
public class AttendanceAdminService {

    public static final String MENU = "attendance";

    private final AttendanceSettings settings;
    private final AttendanceService attendance;
    private final AttendanceCheckRepository checks;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final SettingChanges changes;

    public AttendanceAdminService(AttendanceSettings settings, AttendanceService attendance,
                                  AttendanceCheckRepository checks, MemberDisplayNames names, DisplayTime displayTime,
                                  SettingChanges changes) {
        this.settings = settings;
        this.attendance = attendance;
        this.checks = checks;
        this.names = names;
        this.displayTime = displayTime;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public AttendanceAdminView view(String date) {
        var today = attendance.today();
        var day = date(date).filter(value -> !value.isAfter(today)).orElse(today);
        var rows = checks.findByCheckDateOrderByArrivalRankAsc(day);
        var nicknames = names.of(rows.stream().map(check -> check.getUser().getId()).toList());
        return new AttendanceAdminView(current(), day.toString(), day.minusDays(1).toString(),
                day.isBefore(today) ? day.plusDays(1).toString() : null,
                rows.stream().map(check -> new AttendanceAdminView.Row(check.getId(), check.getArrivalRank(),
                        MemberDisplayNames.nameOf(nicknames, check.getUser().getId()), check.getUser().getUsername(),
                        check.getGreeting(), check.getTypedLength(), check.getDrawnLength(), check.getPoints(),
                        check.getStreakDays(), displayTime.format(check.getCreatedAt()), check.isDeleted())).toList());
    }

    /** Saves what changed; nothing when a value is invalid (400 on its field). */
    @Transactional
    public AttendanceSettingsRequest update(AttendanceSettingsRequest request) {
        check(request.minPoints(), 0, AttendanceSettings.MAX_POINTS, "minPoints", AttendanceSettings.INVALID_POINTS);
        check(request.maxPoints(), 0, AttendanceSettings.MAX_POINTS, "maxPoints", AttendanceSettings.INVALID_POINTS);
        if (request.minPoints() > request.maxPoints()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "minPoints", AttendanceSettings.INVALID_RANGE);
        }
        check(request.greetingLength(), 1, AttendanceSettings.MAX_GREETING_LENGTH, "greetingLength",
                AttendanceSettings.INVALID_GREETING_LENGTH);
        check(request.multiplier(), 1, AttendanceSettings.MAX_MULTIPLIER, "multiplier", AttendanceSettings.INVALID_MULTIPLIER);
        var bonuses = AttendanceSettings.parseBonuses(request.arrivalBonuses()).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "arrivalBonuses", AttendanceSettings.INVALID_ARRIVAL_BONUSES));
        check(request.streakDays(), 0, AttendanceSettings.MAX_STREAK_DAYS, "streakDays", AttendanceSettings.INVALID_STREAK_DAYS);
        check(request.streakBonus(), 0, AttendanceSettings.MAX_POINTS, "streakBonus", AttendanceSettings.INVALID_POINTS);
        check(request.pageSize(), 1, AttendanceSettings.MAX_PAGE_SIZE, "pageSize", AttendanceSettings.INVALID_PAGE_SIZE);
        var now = current();
        number(AttendanceSettings.MIN_POINTS_KEY, now.minPoints(), request.minPoints());
        number(AttendanceSettings.MAX_POINTS_KEY, now.maxPoints(), request.maxPoints());
        number(AttendanceSettings.GREETING_LENGTH_KEY, now.greetingLength(), request.greetingLength());
        number(AttendanceSettings.MULTIPLIER_KEY, now.multiplier(), request.multiplier());
        changes.saveIfChanged(AttendanceSettings.ARRIVAL_BONUSES_KEY, now.arrivalBonuses(),
                AttendanceSettings.joinBonuses(bonuses));
        number(AttendanceSettings.STREAK_DAYS_KEY, now.streakDays(), request.streakDays());
        number(AttendanceSettings.STREAK_BONUS_KEY, now.streakBonus(), request.streakBonus());
        number(AttendanceSettings.PAGE_SIZE_KEY, now.pageSize(), request.pageSize());
        changes.saveIfChanged(AttendanceSettings.ENABLED_KEY, String.valueOf(now.enabled()),
                String.valueOf(request.enabled()));
        return new AttendanceSettingsRequest(request.enabled(), request.minPoints(), request.maxPoints(),
                request.greetingLength(), request.multiplier(), AttendanceSettings.joinBonuses(bonuses),
                request.streakDays(), request.streakBonus(), request.pageSize());
    }

    private AttendanceSettingsRequest current() {
        return new AttendanceSettingsRequest(settings.enabled(), settings.minPoints(), settings.maxPoints(),
                settings.greetingLength(), settings.multiplier(), AttendanceSettings.joinBonuses(settings.arrivalBonuses()),
                settings.streakDays(), settings.streakBonus(), settings.pageSize());
    }

    private void number(String key, int current, int value) {
        changes.saveIfChanged(key, String.valueOf(current), String.valueOf(value));
    }

    private static void check(int value, int min, int max, String field, String message) {
        if (value < min || value > max) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, message);
        }
    }

    private static java.util.Optional<LocalDate> date(String value) {
        try {
            return value == null || value.isBlank() ? java.util.Optional.empty() : java.util.Optional.of(LocalDate.parse(value));
        } catch (DateTimeParseException e) {
            return java.util.Optional.empty();
        }
    }
}
