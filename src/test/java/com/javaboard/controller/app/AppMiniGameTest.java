package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.minigame.snail.SnailSettings;
import com.javaboard.service.minigame.sutda.SutdaSettings;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mini games in the member app: the list and the snail race's rules for everyone, playing for members with the web's
 * rules (the bet taken and paid back, the same daily rounds), and nothing while the game is off. Usernames start with
 * "appgame-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppMiniGameTest extends BoardWebTest {

    @BeforeAll
    void seed() {
        members(Map.of("appgame-player", "앱게임선수", "appgame-limit", "앱게임한도"));
        set("point.enabled", "true");
        set("point.login", "0");
    }

    @AfterAll
    void off() {
        set(SnailSettings.ENABLED_KEY, "false");
        set(SutdaSettings.ENABLED_KEY, "false");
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

    @Test
    void offThereAreNoGamesAndTheAppHasNoButton() throws Exception {
        set(SnailSettings.ENABLED_KEY, "false");
        try {
            // 섯다 is on the web only: the app is not told of it.
            set(SutdaSettings.ENABLED_KEY, "true");
            assertThat(appCall("GET", "/api/v1/app", null, null).body()).contains("\"miniGames\":false");
            assertThat(appCall("GET", "/api/v1/games", null, null).body()).isEqualTo("[]");
            assertThat(appCall("GET", "/api/v1/games/snail", null, null).statusCode()).isEqualTo(404);
            var token = appToken("appgame-limit", PASSWORD);
            assertThat(appCall("POST", "/api/v1/games/snail", token, "{\"snail\":1,\"bet\":200}").statusCode())
                    .isEqualTo(404);
        } finally {
            set(SnailSettings.ENABLED_KEY, "true");
        }
        assertThat(appCall("GET", "/api/v1/app", null, null).body()).contains("\"miniGames\":true");
        var games = appCall("GET", "/api/v1/games", null, null);
        assertThat(games.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<List<String>>read(games.body(), "$[*].key")).containsExactly("snail");
        assertThat(JsonPath.<String>read(games.body(), "$[0].name")).isEqualTo("달팽이 경주");
        set(SutdaSettings.ENABLED_KEY, "false");
    }

    @Test
    void visitorsReadTheRulesAndMembersPlay() throws Exception {
        set(SnailSettings.ENABLED_KEY, "true");
        var rules = appCall("GET", "/api/v1/games/snail", null, null);
        assertThat(rules.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(rules.body(), "$.snails")).isEqualTo(5);
        assertThat(JsonPath.<Integer>read(rules.body(), "$.minBet")).isEqualTo(200);
        assertThat(JsonPath.<List<Integer>>read(rules.body(), "$.bets")).containsExactly(200, 300, 400);
        assertThat(rules.body()).contains("\"firstTimes\":2.5", "\"secondTimes\":1.5", "\"thirdTimes\":0.5");
        assertThat(JsonPath.<Boolean>read(rules.body(), "$.pointsOn")).isTrue();
        assertThat(JsonPath.<Object>read(rules.body(), "$.left")).isNull();
        assertThat(appCall("POST", "/api/v1/games/snail", null, "{\"snail\":1,\"bet\":200}").statusCode())
                .isEqualTo(401);

        points("appgame-player", 10_000);
        var token = appToken("appgame-player", PASSWORD);
        assertThat(JsonPath.<Integer>read(appCall("GET", "/api/v1/games/snail", token, null).body(), "$.left"))
                .isEqualTo(20);
        var played = appCall("POST", "/api/v1/games/snail", token, "{\"snail\":2,\"bet\":300}");
        assertThat(played.statusCode()).isEqualTo(200);
        List<Integer> order = JsonPath.read(played.body(), "$.order");
        assertThat(order).containsExactlyInAnyOrder(1, 2, 3, 4, 5);
        int place = order.indexOf(2) + 1;
        long payout = switch (place) {
            case 1 -> 750;
            case 2 -> 450;
            case 3 -> 150;
            default -> 0;
        };
        assertThat(JsonPath.<Integer>read(played.body(), "$.place")).isEqualTo(place);
        assertThat(JsonPath.<Integer>read(played.body(), "$.payout").longValue()).isEqualTo(payout);
        assertThat(JsonPath.<Integer>read(played.body(), "$.balance").longValue()).isEqualTo(10_000 - 300 + payout);
        assertThat(JsonPath.<Integer>read(played.body(), "$.left")).isEqualTo(19);
        assertThat(points("appgame-player")).isEqualTo(10_000 - 300 + payout);

        var refused = appCall("POST", "/api/v1/games/snail", token, "{\"snail\":9,\"bet\":300}");
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("달팽이를 고르세요.");
    }

    @Test
    void theAppAndTheWebShareTheDailyRounds() throws Exception {
        set(SnailSettings.ENABLED_KEY, "true");
        set(SnailSettings.DAILY_PLAYS_KEY, "1");
        try {
            points("appgame-limit", 10_000);
            var token = appToken("appgame-limit", PASSWORD);
            assertThat(appCall("POST", "/api/v1/games/snail", token, "{\"snail\":1,\"bet\":200}").statusCode())
                    .isEqualTo(200);
            var refused = appCall("POST", "/api/v1/games/snail", token, "{\"snail\":1,\"bet\":200}");
            assertThat(refused.statusCode()).isEqualTo(409);
            assertThat(refused.body()).contains("오늘은 1판을 모두 했습니다.");
            assertThat(page(member("appgame-limit"), "/games/snail")).contains("snail-done");
        } finally {
            set(SnailSettings.DAILY_PLAYS_KEY, "20");
        }
    }
}
