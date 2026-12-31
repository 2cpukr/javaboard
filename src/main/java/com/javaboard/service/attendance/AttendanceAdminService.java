package com.javaboard.service.attendance;

import com.javaboard.dto.settings.SiteSettingRow;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.ScreenSettings;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * The attendance admin screen (menu {@value #MENU}): its settings, saved through {@link ScreenSettings} (audited by
 * key).
 */
@Service
public class AttendanceAdminService {

    public static final String MENU = "attendance";
    static final String PAGE = "/admin/" + MENU;

    private final AttendanceSettings settings;
    private final AttendanceRpsSettings lengths;
    private final ScreenSettings screens;

    public AttendanceAdminService(AttendanceSettings settings, AttendanceRpsSettings lengths, ScreenSettings screens) {
        this.settings = settings;
        this.lengths = lengths;
        this.screens = screens;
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
}
