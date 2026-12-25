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
 * trimmed). The drawn length (within the greeting's limits) and the random points are drawn on the server when the member
 * attends, never sent ahead. With the point system off members cannot attend ({@link AttendanceLimits#requirePointsOn()}); a draw
 * that still happens then (the setting changed meanwhile) gives nothing.
 */
@Component
public class AttendanceRules {

    public static final String GREETING_REQUIRED = "덕담을 입력하세요.";

    private final AttendanceSettings settings;
    private final AttendanceRpsSettings lengths;
    private final PointSettings pointSettings;
    private final RandomGenerator random;

    @Autowired
    public AttendanceRules(AttendanceSettings settings, AttendanceRpsSettings lengths, PointSettings pointSettings) {
        this(settings, lengths, pointSettings, new SecureRandom());
    }

    AttendanceRules(AttendanceSettings settings, AttendanceRpsSettings lengths, PointSettings pointSettings,
                    RandomGenerator random) {
        this.settings = settings;
        this.lengths = lengths;
        this.pointSettings = pointSettings;
        this.random = random;
    }

    public static int length(String greeting) {
        return greeting.codePointCount(0, greeting.length());
    }

    /** The greeting trimmed; 400 when it is empty or its length is not within the settings' limits. */
    public String greeting(String input) {
        return greeting(input, lengths.minLength(), lengths.maxLength());
    }

    /** The greeting trimmed; 400 when it is empty, shorter than {@code min} or longer than {@code max}. */
    static String greeting(String input, int min, int max) {
        var greeting = input == null ? "" : input.strip();
        if (greeting.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "greeting", GREETING_REQUIRED);
        }
        int length = length(greeting);
        if (length < min || length > max) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "greeting", lengthText(min, max));
        }
        return greeting;
    }

    public static String lengthText(int min, int max) {
        return "덕담은 " + min + "~" + max + "자로 입력하세요.";
    }

    /** Draws the points of an attendance: the {@code rank}-th of the day, {@code daysInRow} days in a row. */
    public AttendancePoints draw(String greeting, int rank, int daysInRow) {
        int shortest = lengths.minLength();
        int drawn = shortest + random.nextInt(lengths.maxLength() - shortest + 1);
        int typed = length(greeting);
        if (!pointSettings.enabled()) {
            return new AttendancePoints(typed, drawn, 0, typed == drawn ? settings.multiplier() : 1, rank, 0, daysInRow, 0);
        }
        int points = settings.minPoints() + random.nextInt(settings.maxPoints() - settings.minPoints() + 1);
        return new AttendancePoints(typed, drawn, points, typed == drawn ? settings.multiplier() : 1, rank,
                settings.arrivalBonus(rank), daysInRow, settings.streakBonus(daysInRow));
    }
}
