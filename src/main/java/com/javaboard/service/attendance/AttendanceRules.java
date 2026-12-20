package com.javaboard.service.attendance;

import com.javaboard.domain.attendance.AttendancePoints;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.point.PointSettings;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

/**
 * How a greeting is checked and an attendance's points are drawn. The greeting's length counts characters as people
 * see them (code points: a Korean syllable, a letter, an emoji is one each; spaces inside count, the ends are
 * trimmed). The drawn length (1 to the greeting limit) and the random points are drawn on the server when the member
 * attends, never sent ahead. With the point system off members cannot attend ({@link AttendanceLimits#requirePointsOn()}); a draw
 * that still happens then (the setting changed meanwhile) gives nothing.
 */
@Component
public class AttendanceRules {

    public static final String GREETING_REQUIRED = "덕담을 입력하세요.";

    private final AttendanceSettings settings;
    private final PointSettings pointSettings;
    private final RandomGenerator random;

    @Autowired
    public AttendanceRules(AttendanceSettings settings, PointSettings pointSettings) {
        this(settings, pointSettings, new SecureRandom());
    }

    AttendanceRules(AttendanceSettings settings, PointSettings pointSettings, RandomGenerator random) {
        this.settings = settings;
        this.pointSettings = pointSettings;
        this.random = random;
    }

    public static int length(String greeting) {
        return greeting.codePointCount(0, greeting.length());
    }

    /** The greeting trimmed; 400 when it is empty or longer than the limit. */
    public String greeting(String input) {
        var greeting = input == null ? "" : input.strip();
        if (greeting.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "greeting", GREETING_REQUIRED);
        }
        if (length(greeting) > settings.greetingLength()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "greeting", tooLong(settings.greetingLength()));
        }
        return greeting;
    }

    public static String tooLong(int limit) {
        return "덕담은 " + limit + "자 이내로 입력하세요.";
    }

    /** Draws the points of an attendance: the {@code rank}-th of the day, {@code daysInRow} days in a row. */
    public AttendancePoints draw(String greeting, int rank, int daysInRow) {
        int drawn = 1 + random.nextInt(settings.greetingLength());
        int typed = length(greeting);
        if (!pointSettings.enabled()) {
            return new AttendancePoints(typed, drawn, 0, typed == drawn ? settings.multiplier() : 1, rank, 0, daysInRow, 0);
        }
        int points = settings.minPoints() + random.nextInt(settings.maxPoints() - settings.minPoints() + 1);
        return new AttendancePoints(typed, drawn, points, typed == drawn ? settings.multiplier() : 1, rank,
                settings.arrivalBonus(rank), daysInRow, settings.streakBonus(daysInRow));
    }
}
