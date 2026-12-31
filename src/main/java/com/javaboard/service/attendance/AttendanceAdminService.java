package com.javaboard.service.attendance;

import com.javaboard.dto.attendance.AttendanceAdminView;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.dto.settings.SiteSettingRow;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attendance.AttendanceCheckRepository;
import com.javaboard.service.member.FormerMemberAlias;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.ScreenSettings;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The attendance admin screen (menu {@value #MENU}): its settings, saved through {@link ScreenSettings} (audited by
 * key), and one day's attendance, deleted greetings too.
 */
@Service
public class AttendanceAdminService {

    public static final String MENU = "attendance";
    static final String PAGE = "/admin/" + MENU;

    private final AttendanceSettings settings;
    private final AttendanceRpsSettings lengths;
    private final AttendanceService attendance;
    private final AttendanceCheckRepository checks;
    private final MemberDisplayNames names;
    private final MemberRecords members;
    private final AdminListSettings listSettings;
    private final DisplayTime displayTime;
    private final ScreenSettings screens;

    public AttendanceAdminService(AttendanceSettings settings, AttendanceRpsSettings lengths,
                                  AttendanceService attendance, AttendanceCheckRepository checks, MemberDisplayNames names, MemberRecords members,
                                  AdminListSettings listSettings, DisplayTime displayTime, ScreenSettings screens) {
        this.settings = settings;
        this.lengths = lengths;
        this.attendance = attendance;
        this.checks = checks;
        this.names = names;
        this.members = members;
        this.listSettings = listSettings;
        this.displayTime = displayTime;
        this.screens = screens;
    }

    /** The day {@code date} asks for ({@code yyyy-MM-dd}; today when missing, unreadable or to come). */
    @Transactional(readOnly = true)
    public AttendanceAdminView view(String date) {
        var today = attendance.today();
        var day = date(date).filter(value -> !value.isAfter(today)).orElse(today);
        return new AttendanceAdminView(day.toString(), day.minusDays(1).toString(),
                day.isBefore(today) ? day.plusDays(1).toString() : null);
    }

    /** One page (1-based) of the day's attendance in arrival order, deleted greetings too ({@code admin.page_size} rows). */
    @Transactional(readOnly = true)
    public Page<AttendanceAdminView.Row> rows(String day, int page) {
        var found = checks.findByCheckDateOrderByArrivalRankAsc(LocalDate.parse(day),
                PageRequest.of(PageNavigation.index(page), listSettings.pageSize()));
        var ids = found.stream().map(check -> check.getUser().getId()).distinct().toList();
        var nicknames = names.of(ids);
        var usernames = members.usernames(ids);
        return found.map(check -> new AttendanceAdminView.Row(check.getId(), check.getArrivalRank(),
                MemberDisplayNames.maskedNameOf(nicknames, check.getUser().getId()),
                FormerMemberAlias.masked(usernames.get(check.getUser().getId())),
                !FormerMemberAlias.is(usernames.get(check.getUser().getId())),
                check.getGreeting(), check.getTypedLength(), check.getDrawnLength(), check.getPoints(),
                check.getStreakDays(), displayTime.format(check.getCreatedAt()), check.isDeleted()));
    }

    /** Whose attendance {@code id} is, whole; empty when there is no such row. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return checks.findById(id).map(check -> check.getUser().getId()).map(member -> new LogPersonal(member,
                names.known(member), members.usernames(List.of(member)).get(member), null));
    }

    /** Its settings, those of every game too, as the screen's rows. */
    @Transactional(readOnly = true)
    public List<SiteSettingRow.Card> cards() {
        return screens.cards(PAGE);
    }

    /** Saves what changed; nothing when a value is invalid (400 on its key). */
    @Transactional
    public void update(Map<String, String> values) {
        requireRange(values, AttendanceSettings.MIN_POINTS_KEY, settings.minPoints(), AttendanceSettings.MAX_POINTS_KEY,
                settings.maxPoints(), AttendanceSettings.INVALID_RANGE);
        requireRange(values, AttendanceRpsSettings.MIN_LENGTH_KEY, lengths.minLength(), AttendanceRpsSettings.MAX_LENGTH_KEY,
                lengths.maxLength(), AttendanceSettings.INVALID_LENGTH_RANGE);
        screens.save(PAGE, values);
    }

    /** The two ends as they would stand; one that is no number is refused by its own definition. */
    private static void requireRange(Map<String, String> values, String minKey, int min, String maxKey, int max, String message) {
        if (number(values.get(minKey), min) > number(values.get(maxKey), max)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, minKey, message);
        }
    }

    private static int number(String typed, int now) {
        return typed == null ? now : SiteSettingDefinition.wholeNumber(typed, 0, Integer.MAX_VALUE).map(Integer::parseInt).orElse(now);
    }

    private static java.util.Optional<LocalDate> date(String value) {
        try {
            return value == null || value.isBlank() ? java.util.Optional.empty() : java.util.Optional.of(LocalDate.parse(value));
        } catch (DateTimeParseException e) {
            return java.util.Optional.empty();
        }
    }
}
