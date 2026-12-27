package com.javaboard.service.attendance;

import com.javaboard.domain.attendance.AttendanceCheck;
import com.javaboard.domain.attendance.AttendancePoints;

import java.util.List;
import java.util.Map;

/**
 * One way to attend (출석 게임): the greeting whose length is guessed ({@link GreetingGame}), rock-paper-scissors
 * ({@link RpsGame}), or a site's own game. Implement it as a bean (a site repository puts it under
 * {@code com.javaboard.sites.<site>}) and it is offered in the 출석체크 방식 setting ({@link AttendanceGames}); nothing
 * else changes. The core keeps what every game shares: once a day per account, the arrival rank, one attendance per
 * address a day, the attendance hours, giving and taking back the points, deleting a greeting and the audit log.
 * <p>
 * A game reads the member's text (kept as the attendance's greeting) and choice ({@code choice} of the form), plays
 * one round on the server and returns its points and a short result kept with the attendance
 * ({@code attendance_checks.game_result}, at most {@value #RESULT_LENGTH} characters, e.g. the hands played). Its
 * screen parts are fragments of {@link #template()}: {@code form(view)} (the form posting {@code greeting} and
 * {@code choice} to {@code /attendance}), {@code result(view)} (today's result above the points) and
 * {@code rules(view)} (the rules card). Random draws happen on the server, never in the page.
 */
public interface AttendanceGame {

    int RESULT_LENGTH = 100;

    /** The setting value ({@code attendance.mode}) and {@code attendance_checks.game}: lower case, at most 40 characters. */
    String key();

    /** The name on the settings screen, e.g. "가위바위보". */
    String label();

    /** Where it is listed among the games (smaller first). */
    default int order() {
        return 100;
    }

    /** The template holding the fragments {@code form(view)}, {@code result(view)} and {@code rules(view)}. */
    String template();

    /** What {@code form(view)} and {@code rules(view)} get: the game's settings for the page. */
    Object view();

    /** The rules as sentences for the point policy page (with what deleting a greeting does). */
    List<String> ruleLines();

    /** The member's text and choice checked (400 with the field {@code greeting} when not allowed). */
    Move read(String text, String choice);

    /** Plays one round: the attendance's points and the result to keep (null for none). */
    Outcome play(Move move, Turn turn);

    /** What {@code result(view)} gets for one of this game's attendances. */
    Object resultView(AttendanceCheck check);

    /** Said beside today's points, above {@code result(view)}, e.g. "3 연승 +5점", or null. */
    default String pointsNote(AttendanceCheck check) {
        return null;
    }

    /** The line under a greeting in the day's list, after the time, e.g. "3일 연속". */
    String rowNote(AttendanceCheck check);

    /**
     * Whether the page's list draws the row's result, two lines tall before the greeting, with the template's fragment
     * {@code row(view, initial)}
     * ({@code view} is {@link #resultView}, {@code initial} the first letter of the member's nickname) instead of
     * {@link #rowNote} (which the app still shows, and the page too where there is no result to draw).
     */
    default boolean drawsRows() {
        return false;
    }

    /** A short mark beside a greeting's points in the list (e.g. "5배"), or null. */
    default String rowBadge(AttendanceCheck check) {
        return null;
    }

    /** Whether the page shows today's results counted ({@link #summary(Map)}). */
    default boolean summarizesResults() {
        return false;
    }

    /** Today's results in one line from the count of each kept result, e.g. "승 3명 / 무 1명 / 패 2명". */
    default String summary(Map<String, Long> results) {
        return null;
    }

    /**
     * Whether the week's hall of fame lists each member's longest run ({@code streak_days} with its result) instead of
     * the week's points.
     */
    default boolean ranksByRuns() {
        return false;
    }

    /** A run in the hall of fame, e.g. "3 연승". */
    default String runLabel(int days, String result) {
        return days + "일";
    }

    /** How the hall of fame is ordered, for the app; the page shows no note there (user request). */
    default String rankingNote() {
        return ranksByRuns() ? "이번 주 같은 결과가 가장 길게 이어진 순서입니다." : "이번 주 출석 포인트 합계 순서입니다.";
    }

    /** The member's checked text (kept as the greeting) and choice. */
    record Move(String text, String choice) {
    }

    /**
     * The round's place: the {@code rank}-th attendance of the day, the member's attendance of yesterday (null if none)
     * and whether the point system is on (off: give 0 points).
     */
    record Turn(int rank, AttendanceCheck yesterday, boolean pointsOn) {

        /** Whether yesterday's attendance (not deleted) was of the game {@code key}: a run may go on from it. */
        public boolean yesterdayPlayed(String key) {
            return yesterday != null && !yesterday.isDeleted() && key.equals(yesterday.getGame());
        }
    }

    /** The attendance's points and the result kept with it (null for none). */
    record Outcome(AttendancePoints points, String result) {
    }
}
