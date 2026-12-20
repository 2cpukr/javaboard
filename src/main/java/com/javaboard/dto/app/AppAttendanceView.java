package com.javaboard.dto.app;

import com.javaboard.dto.attendance.AttendancePage;
import com.javaboard.service.attendance.AttendanceGame;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The attendance page for the app: what the web's /attendance shows, without the game's template parts. */
@Schema(description = "출석체크: 달력, 오늘 내 출석, 출석 방법, 고른 날의 출석 목록, 이번 주 순위")
public record AppAttendanceView(
        @Schema(description = "지금 출석할 수 있는 시간인지") boolean open,
        @Schema(description = "포인트가 꺼져 있으면 출석할 수 없음") boolean pointsOn,
        Game game,
        @Schema(description = "로그인한 회원의 오늘 상태(비회원은 null)") Attend attend,
        AttendancePage.Today today,
        AttendancePage.Calendar calendar,
        @Schema(example = "12월 18일") String listDay,
        @Schema(example = "2026-12-18") String listDate,
        List<AttendancePage.Greeting> greetings, long total, int page, int totalPages,
        AttendancePage.Ranking ranking) {

    /**
     * @param key   {@code greeting}(덕담), {@code rps}(가위바위보: choice ROCK·SCISSORS·PAPER) or a site's own game
     * @param form  the game's settings for its form (덕담: 글자 수·점수, 가위바위보: 고를 문구와 길이)
     */
    @Schema(description = "출석 방식")
    public record Game(String key, String label, @Schema(description = "출석 방법 문장") List<String> rules, Object form) {
    }

    /** @param result today's attendance of the member: its points and the game's own values (null until they attend) */
    public record Attend(boolean canAttend, Result result) {
    }

    public record Result(int points, boolean deleted, @Schema(description = "게임마다 다른 결과 값") Object detail) {
    }

    public static AppAttendanceView of(AttendancePage page, AttendanceGame game) {
        var attend = page.attend();
        var result = attend == null || attend.result() == null ? null
                : new Result(attend.result().points(), attend.result().deleted(), attend.result().view());
        var greetings = page.greetings();
        return new AppAttendanceView(page.open(), page.pointsOn(),
                new Game(game.key(), game.label(), game.ruleLines(), page.game().view()),
                attend == null ? null : new Attend(attend.canAttend(), result), page.today(), page.calendar(),
                page.listDay(), page.listDate(), greetings.getContent(), greetings.getTotalElements(),
                greetings.getNumber() + 1, greetings.getTotalPages(), page.ranking());
    }
}
