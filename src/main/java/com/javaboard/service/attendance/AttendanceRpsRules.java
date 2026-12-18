package com.javaboard.service.attendance;

import com.javaboard.domain.attendance.AttendanceCheck;
import com.javaboard.domain.attendance.AttendancePoints;
import com.javaboard.domain.attendance.RpsHand;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.point.PointSettings;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.javaboard.domain.attendance.RpsResult;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The rock-paper-scissors attendance: the member's phrase (between the minimum and maximum length, counted like
 * greetings), the server's hand drawn when the member attends, the points of the result (random within its range),
 * the days in a row with the same result (yesterday's attendance, unless deleted, with the same result continues the
 * run) and the bonus set for that many days. The points go in the attendance's random points; there is no multiplier
 * and no arrival bonus.
 */
@Component
public class AttendanceRpsRules {

    public static final String HAND_REQUIRED = "가위·바위·보 중 하나를 고르세요.";
    public static final String PHRASE_REQUIRED = "한마디를 입력하세요.";

    /** The server's hand and the attendance's points. */
    public record Play(RpsHand server, AttendancePoints points) {
    }

    private final AttendanceRpsSettings settings;
    private final PointSettings pointSettings;
    private final RandomGenerator random;

    @Autowired
    public AttendanceRpsRules(AttendanceRpsSettings settings, PointSettings pointSettings) {
        this(settings, pointSettings, new SecureRandom());
    }

    AttendanceRpsRules(AttendanceRpsSettings settings, PointSettings pointSettings, RandomGenerator random) {
        this.settings = settings;
        this.pointSettings = pointSettings;
        this.random = random;
    }

    /** Whether the site uses the rock-paper-scissors attendance. */
    public boolean on() {
        return settings.rps();
    }

    /** The rules as sentences for the attendance page and the point policy. */
    public List<String> ruleLines() {
        var lines = new ArrayList<String>();
        lines.add("하루 한 번 가위바위보를 하고 한마디(" + settings.minLength() + "~" + settings.maxLength() + "자)를 쓰면 출석합니다.");
        lines.add("이기면 " + settings.points(RpsResult.WIN).text() + ", 비기면 " + settings.points(RpsResult.DRAW).text()
                + ", 지면 " + settings.points(RpsResult.LOSE).text() + " 중 무작위로 받습니다.");
        var bonuses = new ArrayList<String>();
        for (var result : List.of(RpsResult.WIN, RpsResult.LOSE, RpsResult.DRAW)) {
            settings.bonuses(result).forEach((days, bonus) -> {
                if (bonus > 0) {
                    bonuses.add(days + result.streakLabel() + " " + bonus + "점");
                }
            });
        }
        if (!bonuses.isEmpty()) {
            lines.add("같은 결과가 날마다 이어지면 부가 포인트를 받습니다: " + String.join(", ", bonuses) + ".");
        }
        settings.hours().ifPresent(hours -> lines.add("출석 시간은 " + hours.text() + "입니다."));
        if (settings.ipOnce()) {
            lines.add("한 IP에서 하루 한 번만 출석할 수 있습니다.");
        }
        return lines;
    }

    /** The hand picked; 400 when none or an unknown one. */
    public RpsHand hand(String input) {
        if (input != null) {
            for (var hand : RpsHand.values()) {
                if (hand.name().equalsIgnoreCase(input.strip())) {
                    return hand;
                }
            }
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "greeting", HAND_REQUIRED);
    }

    /** The phrase trimmed; 400 when empty, shorter than the minimum or longer than the maximum. */
    public String phrase(String input) {
        var phrase = input == null ? "" : input.strip();
        if (phrase.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "greeting", PHRASE_REQUIRED);
        }
        int length = AttendanceRules.length(phrase);
        if (length < settings.minLength() || length > settings.maxLength()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "greeting", lengthText(settings.minLength(), settings.maxLength()));
        }
        return phrase;
    }

    public static String lengthText(int min, int max) {
        return "한마디는 " + min + "~" + max + "자로 입력하세요.";
    }

    /** Plays the member's {@code hand} as the {@code rank}-th of the day after {@code yesterday} (null if none). */
    public Play play(RpsHand hand, String phrase, int rank, AttendanceCheck yesterday) {
        var server = RpsHand.values()[random.nextInt(RpsHand.values().length)];
        var result = hand.against(server);
        int days = yesterday != null && !yesterday.isDeleted() && yesterday.getRpsResult() == result
                ? yesterday.getStreakDays() + 1 : 1;
        int typed = AttendanceRules.length(phrase);
        if (!pointSettings.enabled()) {
            return new Play(server, new AttendancePoints(typed, 0, 0, 1, rank, 0, days, 0));
        }
        var range = settings.points(result);
        int points = range.min() + random.nextInt(range.max() - range.min() + 1);
        return new Play(server, new AttendancePoints(typed, 0, points, 1, rank, 0, days, settings.bonus(result, days)));
    }
}
