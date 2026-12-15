package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Profiles in the member app: the member writes their own text and makes it public, others read it by public id (empty,
 * not an error, while private), with the web's rules. Usernames start with "appbio-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppBioTest extends BoardWebTest {

    @BeforeAll
    void seed() {
        members(Map.of("appbio-writer", "앱소개쓴이", "appbio-reader", "앱소개독자"));
        board(openGroup("appbio_group", "앱 소개 그룹"), "appbio_board", "앱 소개 게시판", true);
    }

    private String key() {
        return jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = 'appbio-writer'", String.class);
    }

    @Test
    void aMemberWritesTheirProfileAndOthersReadItByPublicId() throws Exception {
        var writer = appToken("appbio-writer", PASSWORD);
        var mine = appCall("GET", "/api/v1/me/bio", writer, null);
        assertThat(mine.statusCode()).as(mine.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(mine.body(), "$.content")).isEmpty();
        assertThat((Boolean) JsonPath.read(mine.body(), "$.open")).isFalse();
        assertThat((Integer) JsonPath.read(mine.body(), "$.maxLength")).isEqualTo(200);

        var profile = "/api/v1/members/" + key() + "/profile";
        assertThat(appCall("PUT", "/api/v1/me/bio", writer, "{\"content\":\"비공개 소개\",\"open\":false}").statusCode())
                .isEqualTo(200);
        List<?> hidden = JsonPath.read(send(request(profile)).body(), "$.parts");
        assertThat(hidden).as("private: empty, not an error").isEmpty();

        var saved = appCall("PUT", "/api/v1/me/bio", writer, "{\"content\":\"자바 개발자 https://example.com\",\"open\":true}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(saved.body(), "$.open")).isTrue();

        var seen = send(request(profile));
        assertThat(seen.statusCode()).as("visitors too").isEqualTo(200);
        assertThat((String) JsonPath.read(seen.body(), "$.nickname")).isEqualTo("앱소개쓴이");
        List<String> hrefs = JsonPath.read(seen.body(), "$.parts[*].href");
        assertThat(hrefs).contains("https://example.com");

        var created = appCall("POST", "/api/v1/boards/appbio_board/articles", writer, "{\"title\":\"소개 글\",\"content\":\"본문\"}");
        long id = ((Number) JsonPath.read(created.body(), "$.id")).longValue();
        var view = appCall("GET", "/api/v1/boards/appbio_board/articles/" + id, appToken("appbio-reader", PASSWORD), null);
        assertThat((Boolean) JsonPath.read(view.body(), "$.article.authorProfile")).isTrue();

        assertThat(appCall("PUT", "/api/v1/me/bio", writer, "{\"content\":\"" + "가".repeat(201) + "\",\"open\":true}")
                .statusCode()).isEqualTo(400);
        assertThat(appCall("PUT", "/api/v1/me/bio", null, "{\"content\":\"\",\"open\":false}").statusCode()).isEqualTo(401);
        assertThat(send(request("/api/v1/members/AAAAAAAAAAAAAAAAAAAAAA/profile")).statusCode()).isEqualTo(404);
    }
}
