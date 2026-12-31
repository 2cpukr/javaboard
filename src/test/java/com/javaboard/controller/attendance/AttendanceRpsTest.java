package com.javaboard.controller.attendance;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.attendance.AttendanceIpPurge;
import com.javaboard.service.attendance.AttendanceLimits;
import com.javaboard.service.attendance.AttendanceGames;
import com.javaboard.service.attendance.AttendanceRpsRules;
import com.javaboard.service.attendance.AttendanceRpsSettings;
import com.javaboard.service.attendance.AttendanceRules;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The rock-paper-scissors attendance (attendance.mode = rps): a hand and a phrase, the result's points, the day's
 * counts, the week's hall of fame by runs, the day's list in arrival order, one attendance per address a day (hash
 * cleared the next day) and the attendance hours. Usernames start with "rps-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AttendanceRpsTest extends BoardWebTest {

    @Autowired
    private AttendanceIpPurge purge;

    @BeforeAll
    void seed() {
        members(Map.of("rps-first", "가위바위보일", "rps-second", "가위바위보이", "rps-address", "가위바위보주소",
                "rps-closed", "가위바위보시간", "rps-lengths", "가위바위보글자"));
        set("point.enabled", "true");
        set("point.login", "0");
        set(AttendanceGames.MODE_KEY, "rps");
        set(AttendanceRpsSettings.WIN_POINTS_KEY, "5-5");
        set(AttendanceRpsSettings.DRAW_POINTS_KEY, "3-3");
        set(AttendanceRpsSettings.LOSE_POINTS_KEY, "1-1");
        set(AttendanceRpsSettings.PHRASES_KEY, "오늘도 힘내서 출석합니다\n좋은 하루 되세요 여러분");
        set(AttendanceRpsSettings.MIN_LENGTH_KEY, "5");
    }

    @AfterEach
    void reset() {
        set(AttendanceRpsSettings.IP_ONCE_KEY, "false");
        set(AttendanceRpsSettings.HOURS_KEY, "");
    }

    /** Today's rows gone: AttendanceTest counts arrival ranks from 1 in the same context. */
    @AfterAll
    void removeAttendances() {
        jdbcTemplate.update("DELETE FROM attendance_checks WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'rps-%')");
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Seoul"));
    }

    private String attend(HttpClient client, String hand, String phrase) throws Exception {
        var fields = new HashMap<String, String>();
        fields.put("greeting", phrase);
        if (hand != null) {
            fields.put("choice", hand);
        }
        var answer = submitForm(client, "/attendance", "/attendance", fields);
        return answer.statusCode() == 302 ? location(answer) : answer.body();
    }

    private Map<String, Object> row(String username) {
        return jdbcTemplate.queryForMap("SELECT c.game, c.game_result, c.points, c.ip_hash "
                + "FROM attendance_checks c JOIN users u ON u.id = c.user_id WHERE u.username = ? AND c.check_date = ?",
                username, today());
    }

    @Test
    void theLengthsShownFollowTheSettings() throws Exception {
        set(AttendanceRpsSettings.MIN_LENGTH_KEY, "7");
        set(AttendanceRpsSettings.MAX_LENGTH_KEY, "33");
        try {
            var member = member("rps-lengths");
            assertThat(page(member, "/attendance")).contains("덕담(7~33자)을 쓰면", "덕담 (7~33자)");
            assertThat(page(member, "/legal/points")).contains("덕담(7~33자)을 쓰면");
            var app = appCall("GET", "/api/v1/attendance", appToken("rps-lengths", PASSWORD), null).body();
            assertThat(app).contains("덕담(7~33자)을 쓰면", "\"minLength\":7", "\"maxLength\":33");
        } finally {
            set(AttendanceRpsSettings.MIN_LENGTH_KEY, "5");
            set(AttendanceRpsSettings.MAX_LENGTH_KEY, "20");
        }
    }

    @Test
    void membersPlayOnceADayAndSeeTheDayInArrivalOrder() throws Exception {
        var first = member("rps-first");
        assertThat(page(first, "/attendance")).contains("attendance-rps-form", "attendance-rps-rules",
                "이기면 5점, 비기면 3점, 지면 1점", "rps-hand", "오늘도 힘내서 출석합니다", "명예의 전당")
                .doesNotContain("attendance-rules ")
                .as("the game's name on the title's line").containsPattern("attendance-game[^>]*>가위바위보<");
        var picked = Pattern.compile("name=\"choice\"[^>]*checked");
        assertThat(picked.matcher(page(first, "/attendance")).results().count()).as("one hand is already picked").isEqualTo(1);
        assertThat(attend(first, null, "오늘도 힘내서 출석합니다")).contains(AttendanceRpsRules.HAND_REQUIRED);
        assertThat(attend(first, "ROCK", "짧아")).contains(AttendanceRules.lengthText(5, 20))
                .as("the hand sent stays picked").containsPattern("value=\"ROCK\"[^>]*checked");
        assertThat(attend(first, "ROCK", "오늘도 힘내서 출석합니다")).isEqualTo("/attendance?attended");
        var played = row("rps-first");
        assertThat(played.get("game")).isEqualTo("rps");
        var hands = ((String) played.get("game_result")).split(":");
        assertThat(hands[0]).as("the member's hand, then the server's").isEqualTo("ROCK");
        assertThat(played.get("ip_hash")).as("one attendance per address is off").isNull();
        int expected = switch (hands[1]) {
            case "SCISSORS" -> 5;
            case "ROCK" -> 3;
            default -> 1;
        };
        assertThat(((Number) played.get("points")).intValue()).isEqualTo(expected);
        assertThat(attend(first, "PAPER", "오늘도 힘내서 출석합니다")).contains("오늘은 이미 출석했습니다.");
        var round = Pattern.compile("rps-round[^>]*aria-label=\"회원 바위, 사이트 (바위|가위|보), [승무패]\".*?"
                + ">vs</span>.*?<img[^>]*rps-site", Pattern.DOTALL);
        assertThat(round.matcher(page(first, "/attendance")).results().count())
                .as("whose hand is whose, in today's result and in the day's list").isEqualTo(2);

        assertThat(page(first, "/attendance")).as("today's points and the run on one line, before the hands")
                .containsPattern(Pattern.compile("attendance-points-line[^>]*>\\s*<span[^>]*><span class=\"attendance-points\">" + expected
                        + "</span>점</span>\\s*<span class=\"attendance-points-note\">1 연[승무패]</span>\\s*</p>\\s*<div class=\"attendance-rps-result"));
        assertThat(page(first, "/attendance")).as("the hands and the run come before the greeting; the member's own row ends with its delete button")
                .containsPattern(Pattern.compile("greeting-rank.*?rps-round.*?rps-member[^>]*>가</span>.*?>1 연[승무패]</span>.*?오늘도 힘내서.*?greeting-line.*?greeting-delete.*?\\d점</p>", Pattern.DOTALL));

        assertThat(attend(member("rps-second"), "PAPER", "좋은 하루 되세요 여러분")).isEqualTo("/attendance?attended");
        var visitor = page(browser(), "/attendance");
        assertThat(visitor).contains("attendance-stats", "ranking-run", "greeting-rps", "1등", "2등",
                "오늘도 힘내서 출석합니다").containsPattern("오늘의 출석 회원 \\d+명").containsPattern("승 \\d+명 / 무 \\d+명 / 패 \\d+명")
                .containsPattern("ranking-run[^>]*>1 연[승무패]<").containsPattern("월 \\d+일 \\(출석 순서\\)")
                .as("a list of one page has nothing below it").doesNotContain("attendance-pages");
        assertThat(visitor.indexOf("가위바위보일")).as("arrival order").isLessThan(visitor.lastIndexOf("가위바위보이"));
        assertThat(page(browser(), "/attendance?date=" + today().minusDays(400))).contains("이 날짜에 출석이 없습니다.");
        assertThat(page(first, "/legal/points")).contains("가위바위보");
    }

    @Test
    void oneAttendancePerAddressADayAndOnlyInTheHours() throws Exception {
        set(AttendanceRpsSettings.HOURS_KEY, "00:00-00:00");
        var closed = member("rps-closed");
        if (!java.time.LocalTime.now(ZoneId.of("Asia/Seoul")).toString().startsWith("00:00")) {
            assertThat(page(closed, "/attendance")).contains("attendance-closed").doesNotContain("attendance-rps-form");
            assertThat(attend(closed, "ROCK", "오늘도 힘내서 출석합니다")).contains(AttendanceLimits.CLOSED);
        }
        set(AttendanceRpsSettings.HOURS_KEY, "");
        set(AttendanceRpsSettings.IP_ONCE_KEY, "true");
        assertThat(attend(closed, "SCISSORS", "오늘도 힘내서 출석합니다")).isEqualTo("/attendance?attended");
        assertThat(row("rps-closed").get("ip_hash")).as("only a hash of the day and the address").isNotNull()
                .asString().doesNotContain("127.0.0.1").hasSize(64);
        assertThat(attend(member("rps-address"), "ROCK", "오늘도 힘내서 출석합니다")).contains(AttendanceLimits.SAME_ADDRESS);

        assertThat(purge.purgeBefore(today().plusDays(1))).isGreaterThanOrEqualTo(1);
        assertThat(row("rps-closed").get("ip_hash")).as("cleared the next day").isNull();
    }
}
