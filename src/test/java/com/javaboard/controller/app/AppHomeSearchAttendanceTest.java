package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.attendance.AttendanceSettings;
import com.javaboard.service.board.home.AppHomeLayout;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The app's home, site search and attendance ({@code /api/v1/home}, {@code /api/v1/search}, {@code /api/v1/attendance}):
 * the same posts and rules as the web pages, only from boards the caller may read. Usernames start with "apphs-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppHomeSearchAttendanceTest extends BoardWebTest {

    private final Map<String, String> before = new LinkedHashMap<>();
    private long open;
    private long hidden;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("apphs-writer", "앱첫화면쓴이", "apphs-attend", "앱출석회원", "apphs-other", "앱출석다른"));
        var group = openGroup("apphs_group", "앱 첫 화면 그룹");
        var everyone = board(group, "apphs_open", "앱 첫 화면 공개", true);
        var members = board(group, "apphs_members", "앱 첫 화면 회원", true);
        allow("BOARD", members.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "2");
        allow("BOARD", members.getId(), AclPermission.READ, AclSubjectType.LEVEL, "2");
        allow("BOARD", members.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
        var writer = member("apphs-writer");
        open = write(writer, everyone, "딸기우유 앱 첫 화면 글", "누구나 보는 내용");
        hidden = write(writer, members, "딸기우유 회원만 보는 글", "회원 내용");
        write(writer, everyone, "앱 상자 두 번째 글", "누구나 보는 내용");
        set("point.enabled", "true");
        set(AttendanceSettings.ENABLED_KEY, "true");
        set(AttendanceSettings.MIN_POINTS_KEY, "3");
        set(AttendanceSettings.MAX_POINTS_KEY, "3");
    }

    @AfterAll
    void restore() {
        // Other attendance tests share the day: leave none of this class's attendances (a deleted one keeps its rank).
        jdbcTemplate.update("DELETE FROM attendance_checks WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'apphs-%')");
        before.forEach((key, value) -> jdbcTemplate.update(
                "UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key));
    }

    private void set(String key, String value) {
        before.putIfAbsent(key, jdbcTemplate.queryForObject(
                "SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, key));
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key))
                .as(key).isEqualTo(1);
    }

    private static List<Integer> ids(String body, String path) {
        return JsonPath.read(body, path);
    }

    @Test
    void theHomeListsOnlyPostsTheCallerMayRead() throws Exception {
        var visitor = appCall("GET", "/api/v1/home", null, null);
        assertThat(visitor.statusCode()).as(visitor.body()).isEqualTo(200);
        assertThat(ids(visitor.body(), "$.recent[*].article.id")).contains((int) open).doesNotContain((int) hidden);
        assertThat((List<String>) JsonPath.read(visitor.body(), "$.recent[?(@.article.id == " + open + ")].boardCode"))
                .containsExactly("apphs_open");
        assertThat((List<?>) JsonPath.read(visitor.body(), "$.popular")).isNotNull();
        assertThat((List<?>) JsonPath.read(visitor.body(), "$.groups")).isNotNull();

        var member = appCall("GET", "/api/v1/home", appToken("apphs-writer", PASSWORD), null);
        assertThat(ids(member.body(), "$.recent[*].article.id")).contains((int) open, (int) hidden);
    }

    @Test
    void theAppBoardTabFollowsItsOwnSettings() throws Exception {
        set(AppHomeLayout.BOARDS_KEY, "apphs_open");
        set(AppHomeLayout.POSTS_KEY, "1");
        try {
            var body = appCall("GET", "/api/v1/home", null, null).body();
            assertThat((List<String>) JsonPath.read(body, "$.groups[*].boards[*].code")).containsExactly("apphs_open");
            assertThat((List<?>) JsonPath.read(body, "$.groups[0].boards[0].articles")).hasSize(1);
            assertThat((List<?>) JsonPath.read(body, "$.popular")).isNotNull();
        } finally {
            set(AppHomeLayout.BOARDS_KEY, "");
            set(AppHomeLayout.POSTS_KEY, "3");
        }
    }

    @Test
    void siteSearchFindsReadablePostsAndRefusesShortWords() throws Exception {
        var path = "/api/v1/search?q=" + URLEncoder.encode("딸기우유", StandardCharsets.UTF_8);
        var visitor = appCall("GET", path, null, null);
        assertThat(visitor.statusCode()).as(visitor.body()).isEqualTo(200);
        assertThat(ids(visitor.body(), "$.results[*].id")).containsExactly((int) open);
        assertThat((String) JsonPath.read(visitor.body(), "$.results[0].boardCode")).isEqualTo("apphs_open");
        assertThat((List<Boolean>) JsonPath.read(visitor.body(), "$.results[0].title[*].match")).contains(true);
        assertThat((Integer) JsonPath.read(visitor.body(), "$.total")).isEqualTo(1);
        assertThat((String) JsonPath.read(visitor.body(), "$.sort")).isEqualTo("RELEVANCE");
        assertThat((Object) JsonPath.read(visitor.body(), "$.refusal")).isNull();

        var member = appCall("GET", path + "&sort=RECENT", appToken("apphs-writer", PASSWORD), null);
        assertThat(ids(member.body(), "$.results[*].id")).containsExactly((int) hidden, (int) open);
        assertThat((List<?>) JsonPath.read(member.body(), "$.tabs")).hasSize(2);

        var shortWord = appCall("GET", "/api/v1/search?q=" + URLEncoder.encode("딸기", StandardCharsets.UTF_8), null, null);
        assertThat(shortWord.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(shortWord.body(), "$.refusal")).isNotBlank();
        assertThat((List<?>) JsonPath.read(shortWord.body(), "$.results")).isEmpty();
        assertThat((List<?>) JsonPath.read(appCall("GET", "/api/v1/search", null, null).body(), "$.results")).isEmpty();
    }

    @Test
    void aMemberAttendsOnceADayAndDeletesTheGreeting() throws Exception {
        var visitor = appCall("GET", "/api/v1/attendance", null, null);
        assertThat(visitor.statusCode()).as(visitor.body()).isEqualTo(200);
        assertThat((Object) JsonPath.read(visitor.body(), "$.attend")).isNull();
        assertThat((String) JsonPath.read(visitor.body(), "$.game.key")).isEqualTo("greeting");
        assertThat((List<?>) JsonPath.read(visitor.body(), "$.game.rules")).isNotEmpty();
        assertThat((List<?>) JsonPath.read(visitor.body(), "$.calendar.weeks")).isNotEmpty();
        assertThat(appCall("POST", "/api/v1/attendance", null, "{\"greeting\":\"안녕하세요\"}").statusCode()).isEqualTo(401);

        var token = appToken("apphs-attend", PASSWORD);
        assertThat((Boolean) JsonPath.read(appCall("GET", "/api/v1/attendance", token, null).body(), "$.attend.canAttend"))
                .isTrue();
        assertThat(appCall("POST", "/api/v1/attendance", token, "{\"greeting\":\"줄\\n바꿈\"}").statusCode())
                .as("the web form's rules").isEqualTo(400);
        var attended = appCall("POST", "/api/v1/attendance", token, "{\"greeting\":\"앱에서 출석합니다\"}");
        assertThat(attended.statusCode()).as(attended.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(attended.body(), "$.attend.canAttend")).isFalse();
        assertThat((Integer) JsonPath.read(attended.body(), "$.attend.result.points")).isGreaterThanOrEqualTo(3);
        List<Integer> mine = JsonPath.read(attended.body(), "$.greetings[?(@.mine == true)].id");
        assertThat(mine).hasSize(1);
        assertThat((List<String>) JsonPath.read(attended.body(), "$.greetings[?(@.mine == true)].greeting"))
                .containsExactly("앱에서 출석합니다");
        assertThat(appCall("POST", "/api/v1/attendance", token, "{\"greeting\":\"한 번 더\"}").statusCode())
                .as("once a day").isEqualTo(409);

        var other = appToken("apphs-other", PASSWORD);
        assertThat(appCall("DELETE", "/api/v1/attendance/" + mine.get(0), other, null).statusCode())
                .as("another member's greeting").isNotEqualTo(204);
        assertThat(appCall("DELETE", "/api/v1/attendance/" + mine.get(0), token, null).statusCode()).isEqualTo(204);
        var after = appCall("GET", "/api/v1/attendance", token, null);
        assertThat((Boolean) JsonPath.read(after.body(), "$.attend.result.deleted")).isTrue();
        assertThat((Boolean) JsonPath.read(after.body(), "$.attend.canAttend")).isFalse();

        assertThat(appCall("GET", "/api/v1/app", null, null).body()).contains("\"attendance\":true");
        set(AttendanceSettings.ENABLED_KEY, "false");
        try {
            assertThat(appCall("GET", "/api/v1/attendance", token, null).statusCode()).isEqualTo(404);
            assertThat(appCall("GET", "/api/v1/app", null, null).body()).contains("\"attendance\":false");
        } finally {
            set(AttendanceSettings.ENABLED_KEY, "true");
        }
    }
}
