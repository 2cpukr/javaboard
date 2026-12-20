package com.javaboard.controller.attendance;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.attendance.AttendanceCheck;
import com.javaboard.domain.attendance.AttendancePoints;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.attendance.AttendanceGame;
import com.javaboard.service.attendance.AttendanceGames;
import com.javaboard.service.attendance.AttendanceRules;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A site adds an attendance game with a bean and a template only (AttendanceGame): it is offered in 출석체크 방식, its
 * form, result and rules show on the attendance page, the core keeps once a day and the points, and its result is
 * kept with the attendance. The game here flips a coin; the server always shows heads. Usernames start with "coin-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AttendanceGameExtensionTest extends BoardWebTest {

    @TestConfiguration
    static class CoinGameConfig {
        @Bean
        AttendanceGame coinGame() {
            return new CoinGame();
        }
    }

    /** Guess the coin: 7 points when right, 1 when wrong; kept as "guess:coin". */
    static class CoinGame implements AttendanceGame {
        @Override public String key() { return "coin-test"; }
        @Override public String label() { return "동전 맞히기"; }
        @Override public String template() { return "fragments/attendance-games/coin-test"; }
        @Override public Object view() { return "동전 앞뒤를 맞히면 7점"; }
        @Override public List<String> ruleLines() { return List.of("동전 앞뒤를 맞히면 7점을 받습니다."); }

        @Override
        public Move read(String text, String choice) {
            if (!"HEADS".equals(choice) && !"TAILS".equals(choice)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "greeting", "앞이나 뒤를 고르세요.");
            }
            return new Move(text == null || text.isBlank() ? "동전" : text.strip(), choice);
        }

        @Override
        public Outcome play(Move move, Turn turn) {
            boolean right = "HEADS".equals(move.choice());
            int points = turn.pointsOn() ? (right ? 7 : 1) : 0;
            int days = turn.yesterdayPlayed(key()) ? turn.yesterday().getStreakDays() + 1 : 1;
            return new Outcome(new AttendancePoints(AttendanceRules.length(move.text()), 0, points, 1, turn.rank(), 0,
                    days, 0), move.choice() + ":HEADS");
        }

        @Override
        public Object resultView(AttendanceCheck check) {
            return "고른 면 " + check.getGameResult().split(":")[0];
        }

        @Override
        public String rowNote(AttendanceCheck check) {
            return check.getGameResult().startsWith("HEADS") ? "동전 맞힘" : "동전 틀림";
        }

        @Override public boolean summarizesResults() { return true; }

        @Override
        public String summary(Map<String, Long> results) {
            return "맞힌 회원 " + results.getOrDefault("HEADS:HEADS", 0L) + "명";
        }
    }

    @Autowired
    private AttendanceGames games;

    @BeforeAll
    void seed() {
        members(Map.of("coin-right", "동전맞힘", "coin-wrong", "동전틀림"));
        set("point.enabled", "true");
        set("point.login", "0");
        set(AttendanceGames.MODE_KEY, "coin-test");
    }

    private void set(String key, String value) {
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key))
                .as(key).isEqualTo(1);
    }

    private String attend(HttpClient client, String choice) throws Exception {
        var fields = new java.util.HashMap<String, String>();
        fields.put("greeting", "앞이다");
        if (choice != null) {
            fields.put("choice", choice);
        }
        var answer = submitForm(client, "/attendance", "/attendance", fields);
        return answer.statusCode() == 302 ? location(answer) : answer.body();
    }

    @Test
    void theSitesGameIsOfferedAndPlayedWithTheCoreRules() throws Exception {
        assertThat(games.siteSettings()).singleElement().extracting(SiteSettingDefinition::choices).asInstanceOf(
                org.assertj.core.api.InstanceOfAssertFactories.LIST).extracting("value")
                .containsExactly("greeting", "rps", "coin-test");

        var right = member("coin-right");
        assertThat(page(right, "/attendance")).contains("coin-form", "coin-rules", "동전 앞뒤를 맞히면 7점")
                .doesNotContain("attendance-rps-form", "attendance-rules ");
        assertThat(attend(right, null)).contains("앞이나 뒤를 고르세요.");
        assertThat(attend(right, "HEADS")).isEqualTo("/attendance?attended");
        assertThat(attend(right, "TAILS")).as("once a day stays the core's").contains("오늘은 이미 출석했습니다.");
        assertThat(attend(member("coin-wrong"), "TAILS")).isEqualTo("/attendance?attended");

        var row = jdbcTemplate.queryForMap("SELECT c.game, c.game_result, c.points FROM attendance_checks c "
                + "JOIN users u ON u.id = c.user_id WHERE u.username = 'coin-right'");
        assertThat(row).containsEntry("GAME", "coin-test").containsEntry("GAME_RESULT", "HEADS:HEADS");
        assertThat(((Number) row.get("POINTS")).intValue()).isEqualTo(7);
        assertThat(jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = 'coin-wrong'", Integer.class)).as("the core gave the points").isEqualTo(1);

        assertThat(page(right, "/attendance")).contains("coin-result", "고른 면 HEADS", "맞힌 회원 1명",
                "greeting-coin-test", "동전 맞힘", "동전 틀림", "이번 주 출석 포인트 합계 순서입니다.");
        assertThat(page(right, "/policies/points")).contains("동전 앞뒤를 맞히면 7점을 받습니다.");
    }
}
