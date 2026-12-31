package com.javaboard.controller.minigame;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.minigame.snail.SnailSettings;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The snail race (minigame.snail.*): off by default (404, no icon), a bet's points taken and paid back by the
 * server-drawn place, the daily limit, the bet range, too few points, and past days' counts deleted. Usernames start
 * with "snail-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SnailGameTest extends BoardWebTest {

    private static final Pattern PICKED = Pattern.compile("name=\"snail\"[^>]*checked");

    @Autowired
    private MiniGamePlays plays;

    @BeforeAll
    void seed() {
        members(Map.of("snail-player", "달팽이선수", "snail-limit", "달팽이한도", "snail-poor", "달팽이가난",
                "snail-range", "달팽이범위"));
        set("point.enabled", "true");
        set("point.login", "0");
        set(SnailSettings.ENABLED_KEY, "true");
    }

    @AfterAll
    void off() {
        set(SnailSettings.ENABLED_KEY, "false");
        set(SnailSettings.DAILY_PLAYS_KEY, "20");
        set("point.enabled", "false");
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }

    private void points(String username, long points) {
        jdbcTemplate.update("UPDATE users SET points = ? WHERE username = ?", points, username);
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private String bet(HttpClient client, int snail, long bet) throws Exception {
        var answer = submitForm(client, "/games/snail", "/games/snail", Map.of("snail", snail, "bet", bet));
        return answer.statusCode() == 302 ? page(client, location(answer)) : answer.body();
    }

    @Test
    void offByDefaultHidesThePagesAndTheIcon() throws Exception {
        // A member's pages: visitors' pages may be cached for a few seconds.
        var member = member("snail-range");
        set(SnailSettings.ENABLED_KEY, "false");
        try {
            assertThat(get(browser(), "/games/snail").statusCode()).isEqualTo(404);
            assertThat(get(browser(), "/games").statusCode()).isEqualTo(404);
            assertThat(page(member, "/attendance")).doesNotContain("data-game");
        } finally {
            set(SnailSettings.ENABLED_KEY, "true");
        }
        assertThat(page(member, "/attendance")).as("its own shortcut")
                .containsPattern("<a href=\"/games/snail\" title=\"달팽이 경주\" [^>]*data-game=\"snail\">\\s*<svg");
        assertThat(page(browser(), "/games")).contains("달팽이 경주", "/games/snail");
        assertThat(page(browser(), "/games/snail")).contains("게임 방법", "1등이면 입력한 포인트의 2.5배를 받아요.",
                "3등이면 입력한 포인트의 0.5배를 돌려받아요.", "snail-login")
                .doesNotContain("snail-form");
    }

    @Test
    void theBetIsTakenAndThePlacePaysBack() throws Exception {
        points("snail-player", 10_000);
        var player = member("snail-player");
        assertThat(page(player, "/games/snail")).contains("snail-form", "남은 판 20<")
                .as("the least bet waits in the box").containsPattern("id=\"bet\"[^>]*value=\"200\"")
                .containsPattern("aria-pressed=\"true\"[^>]*data-bet=\"200\"").containsPattern("aria-pressed=\"false\"[^>]*data-bet=\"300\"");
        assertThat(PICKED.matcher(page(player, "/games/snail")).results().count()).as("one snail is already picked").isEqualTo(1);
        var result = bet(player, 2, 300);
        var order = result.replaceAll("(?s).*data-order=\"([0-9,]+)\".*", "$1");
        assertThat(order.split(",")).hasSize(5).containsExactlyInAnyOrder("1", "2", "3", "4", "5");
        int place = java.util.List.of(order.split(",")).indexOf("2") + 1;
        long payout = switch (place) {
            case 1 -> 750;
            case 2 -> 450;
            case 3 -> 150;
            default -> 0;
        };
        assertThat(points("snail-player")).isEqualTo(10_000 - 300 + payout);
        assertThat(result).contains("snail-result", "2번 달팽이가 " + place + "등을 했어요.", "남은 판 19<");
        var entries = jdbcTemplate.queryForList("SELECT h.delta_points, h.ref_action, h.ref_id FROM point_histories h "
                + "JOIN users u ON u.id = h.user_id WHERE u.username = 'snail-player' ORDER BY h.id");
        assertThat(entries).hasSize(payout > 0 ? 2 : 1);
        assertThat(entries.getFirst()).containsEntry("REF_ACTION", "MINIGAME").containsEntry("DELTA_POINTS", -300L);
        assertThat((String) entries.getFirst().get("REF_ID")).startsWith("snail:").endsWith(":1");
        assertThat(jdbcTemplate.queryForObject("SELECT net_points FROM minigame_plays WHERE user_id = ? AND game = 'snail'",
                Long.class, userId("snail-player"))).as("won less lost, for the ranking").isEqualTo(payout - 300);
    }

    @Test
    void aMemberPlaysAtMostTheDailyRounds() throws Exception {
        set(SnailSettings.DAILY_PLAYS_KEY, "2");
        try {
            points("snail-limit", 10_000);
            var player = member("snail-limit");
            bet(player, 1, 200);
            assertThat(bet(player, 1, 200)).contains("snail-result", "snail-done");
            assertThat(page(player, "/games/snail")).contains("snail-done").doesNotContain("snail-form");
            var token = page(player, "/games/snail").replaceAll("(?s).*name=\"_csrf\" value=\"([^\"]+)\".*", "$1");
            var refused = postForm(player, "/games/snail", Map.of("snail", 1, "bet", 200, "_csrf", token));
            assertThat(refused.body()).contains("오늘은 2판을 모두 했습니다.");
            assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM point_histories h JOIN users u ON u.id = h.user_id "
                    + "WHERE u.username = 'snail-limit' AND h.delta_points = -200", Integer.class)).isEqualTo(2);
        } finally {
            set(SnailSettings.DAILY_PLAYS_KEY, "20");
        }
    }

    @Test
    void betsOutOfRangeOrBeyondThePointsAreRefused() throws Exception {
        points("snail-range", 10_000);
        var player = member("snail-range");
        assertThat(bet(player, 1, 100)).contains("포인트는 200~1000점 사이로 거세요.");
        assertThat(bet(player, 4, 5000)).contains("포인트는 200~1000점 사이로 거세요.")
                .as("the snail sent stays picked").containsPattern("name=\"snail\" value=\"4\"[^>]*checked");
        assertThat(bet(player, 9, 200)).contains("달팽이를 고르세요.");
        assertThat(points("snail-range")).isEqualTo(10_000);

        points("snail-poor", 100);
        var poor = member("snail-poor");
        assertThat(bet(poor, 1, 200)).contains("포인트가 부족합니다.");
        assertThat(points("snail-poor")).isEqualTo(100);
        assertThat(page(poor, "/games/snail")).contains("남은 판 20<");
    }

    @Test
    void pastDaysCountsAreDeleted() {
        var userId = Long.valueOf(userId("snail-player"));
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        jdbcTemplate.update("INSERT INTO minigame_plays (user_id, play_date, game, plays, updated_at) "
                + "VALUES (?, ?, 'snail', 3, CURRENT_TIMESTAMP)", userId, today.minusDays(1));
        assertThat(plays.purgeBefore(today)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM minigame_plays WHERE play_date < ?", Integer.class,
                today)).isZero();
    }
}
