package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Request limits of the member app (settings group "앱"): every request and the changing ones counted per member, or
 * per address when not signed in, 429 with when to try again, and a block for the minutes set. Usernames start with
 * "applimit-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppRateLimitTest extends BoardWebTest {

    @BeforeAll
    void seed() {
        members(Map.of("applimit-writer", "앱한도쓴이", "applimit-reader", "앱한도읽은이", "applimit-other", "앱한도다른"));
        board(openGroup("applimit_group", "앱 한도 그룹"), "applimit_board", "앱 한도 게시판", true);
    }

    @AfterEach
    void noLimits() {
        setting("app.rate_limits", "");
        setting("app.write_rate_limits", "");
        setting("app.rate_block_minutes", "5");
    }

    private void setting(String key, String value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
    }

    private HttpResponse<String> post(String token, String title) throws Exception {
        return appCall("POST", "/api/v1/boards/applimit_board/articles", token,
                "{\"title\":\"" + title + "\",\"content\":\"내용\"}");
    }

    private static long retryAfter(HttpResponse<String> refused) {
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(429);
        long header = Long.parseLong(refused.headers().firstValue("Retry-After").orElseThrow());
        assertThat(((Number) JsonPath.read(refused.body(), "$.retryAfterSeconds")).longValue()).isEqualTo(header);
        assertThat((String) JsonPath.read(refused.body(), "$.detail")).isEqualTo("요청이 너무 많습니다. 잠시 후 다시 시도하세요.");
        return header;
    }

    @Test
    void theSettingsAreInTheAppGroupWithDefaults() {
        var group = jdbcTemplate.queryForList("SELECT s.setting_key FROM site_settings s JOIN site_setting_groups g "
                + "ON s.group_id = g.id WHERE g.name = '스로틀링' AND s.setting_key LIKE 'app.%rate%'", String.class);
        assertThat(group).containsExactlyInAnyOrder("app.rate_limits", "app.write_rate_limits", "app.rate_block_minutes");
    }

    @Test
    void writingTooFastIsRefusedUntilTheWindowEndsWhileReadingGoesOn() throws Exception {
        var writer = appToken("applimit-writer", PASSWORD);
        var other = appToken("applimit-other", PASSWORD);
        setting("app.write_rate_limits", "1분 2");
        setting("app.rate_block_minutes", "0");
        assertThat(post(writer, "하나").statusCode()).isEqualTo(201);
        assertThat(post(writer, "둘").statusCode()).isEqualTo(201);
        assertThat(retryAfter(post(writer, "셋"))).isBetween(1L, 60L);
        // Going over is kept once in the throttling records (not the security log), not for every request refused after.
        assertThat(retryAfter(post(writer, "넷"))).isBetween(1L, 60L);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM rate_limit_logs WHERE area = 'APP' AND user_id = ?",
                Integer.class, Long.valueOf(userId("applimit-writer")))).isEqualTo(1);
        assertThat(appCall("GET", "/api/v1/boards/applimit_board/articles", writer, null).statusCode()).isEqualTo(200);
        assertThat(post(other, "다른 회원").statusCode())
                .as("counted per member").isEqualTo(201);
    }

    @Test
    void goingOverBlocksEveryRequestOfThatMemberForTheMinutesSet() throws Exception {
        var reader = appToken("applimit-reader", PASSWORD);
        setting("app.rate_limits", "1분 3");
        setting("app.rate_block_minutes", "2");
        for (int i = 0; i < 3; i++) {
            assertThat(appCall("GET", "/api/v1/me", reader, null).statusCode()).isEqualTo(200);
        }
        assertThat(retryAfter(appCall("GET", "/api/v1/me", reader, null))).isEqualTo(120);
        setting("app.rate_limits", "");
        assertThat(retryAfter(appCall("GET", "/api/v1/boards", reader, null))).as("still blocked").isBetween(115L, 120L);
        assertThat(appCall("GET", "/api/v1/app", null, null).statusCode()).as("the app information is open").isEqualTo(200);
    }

    /** User decision 2026-12-28: of several lines only the checked ones are told of; the others refuse and are recorded. */
    @Test
    void onlyTheCheckedLineAlertsAdministrators() throws Exception {
        var reader = appToken("applimit-other", PASSWORD);
        var records = "SELECT COUNT(*) FROM rate_limit_logs WHERE area = 'APP'";
        var alerts = "SELECT COUNT(*) FROM admin_alerts WHERE alert_key = 'area:APP'";
        jdbcTemplate.update("DELETE FROM admin_alerts WHERE alert_key = 'area:APP'");
        setting("security.rate_limit_alert_minutes", "0");
        setting("app.rate_block_minutes", "0");
        try {
            int before = jdbcTemplate.queryForObject(records, Integer.class);
            setting("app.rate_limits", "2분 1 알림 없음\n3시간 2");
            assertThat(appCall("GET", "/api/v1/me", reader, null).statusCode()).isEqualTo(200);
            retryAfter(appCall("GET", "/api/v1/me", reader, null));
            assertThat(jdbcTemplate.queryForObject(records, Integer.class)).isEqualTo(before + 1);
            assertThat(jdbcTemplate.queryForObject(alerts, Integer.class)).isZero();
            retryAfter(appCall("GET", "/api/v1/me", reader, null));
            assertThat(jdbcTemplate.queryForObject(records, Integer.class)).isEqualTo(before + 2);
            assertThat(jdbcTemplate.queryForObject(alerts, Integer.class)).isEqualTo(1);
        } finally {
            setting("security.rate_limit_alert_minutes", "10");
            jdbcTemplate.update("DELETE FROM admin_alerts WHERE alert_key = 'area:APP'");
        }
    }

    @Test
    void visitorsAreCountedByAddress() throws Exception {
        setting("app.rate_limits", "1분 2");
        setting("app.rate_block_minutes", "0");
        assertThat(send(request("/api/v1/boards")).statusCode()).isEqualTo(200);
        assertThat(send(request("/api/v1/boards")).statusCode()).isEqualTo(200);
        assertThat(retryAfter(send(request("/api/v1/boards")))).isBetween(1L, 60L);
    }
}
