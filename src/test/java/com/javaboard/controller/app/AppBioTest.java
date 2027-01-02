package com.javaboard.controller.app;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.controller.board.BoardWebTest;
import com.jayway.jsonpath.JsonPath;
import com.javaboard.service.member.MemberBioSwitch;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Profiles in the member app: the member writes their own text and makes it public, others read it by public id (empty,
 * not an error, while private), with the web's rules. Usernames start with "appbio-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppBioTest extends BoardWebTest {

    @Autowired

    private SettingCache settingCache;


    @BeforeAll
    void seed() {
        members(Map.of("appbio-writer", "앱소개쓴이", "appbio-reader", "앱소개독자"));
        board(openGroup("appbio_group", "앱 소개 그룹"), "appbio_board", "앱 소개 게시판", true);
    }

    private String key() {
        return jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = 'appbio-writer'", String.class);
    }

    private void switchProfiles(boolean on) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", String.valueOf(on),
                MemberBioSwitch.KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(MemberBioSwitch.KEY));
    }

    private void switchSignatures(boolean on) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", String.valueOf(on),
                MemberBioSwitch.SIGNATURE_KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(MemberBioSwitch.SIGNATURE_KEY));
    }

    @AfterEach
    void off() {
        switchProfiles(false);
        switchSignatures(false);
    }

    @Test
    void aMemberWritesASignatureShownUnderTheirPosts() throws Exception {
        var writer = appToken("appbio-writer", PASSWORD);
        assertThat(appCall("GET", "/api/v1/me/signature", writer, null).statusCode()).as("off").isEqualTo(404);
        switchSignatures(true);
        var mine = appCall("GET", "/api/v1/me/signature", writer, null);
        assertThat(mine.statusCode()).as(mine.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(mine.body(), "$.signature")).isEmpty();
        assertThat((Integer) JsonPath.read(mine.body(), "$.maxLength")).isEqualTo(200);

        var saved = appCall("PUT", "/api/v1/me/signature", writer, "{\"signature\":\"앱 서명 https://example.com/s\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(saved.body(), "$.signature")).isEqualTo("앱 서명 https://example.com/s");

        var created = appCall("POST", "/api/v1/boards/appbio_board/articles", writer, "{\"title\":\"서명 글\",\"content\":\"본문\"}");
        long id = ((Number) JsonPath.read(created.body(), "$.id")).longValue();
        var view = appCall("GET", "/api/v1/boards/appbio_board/articles/" + id, appToken("appbio-reader", PASSWORD), null);
        List<String> hrefs = JsonPath.read(view.body(), "$.article.authorSignature[*].href");
        assertThat(hrefs).contains("https://example.com/s");

        assertThat(appCall("PUT", "/api/v1/me/signature", writer, "{\"signature\":\"" + "가".repeat(201) + "\"}")
                .statusCode()).isEqualTo(400);
        assertThat(appCall("PUT", "/api/v1/me/signature", writer, "{\"signature\":\"\"}").statusCode()).isEqualTo(200);
        var cleared = appCall("GET", "/api/v1/boards/appbio_board/articles/" + id, appToken("appbio-reader", PASSWORD), null);
        assertThat(cleared.body()).doesNotContain("authorSignature");
    }

    @Test
    void whileAdministratorsHaveNotSwitchedProfilesOnThereIsNone() throws Exception {
        switchProfiles(false);
        var writer = appToken("appbio-writer", PASSWORD);
        assertThat(appCall("GET", "/api/v1/me/bio", writer, null).statusCode()).isEqualTo(404);
        assertThat(appCall("PUT", "/api/v1/me/bio", writer, "{\"content\":\"소개\",\"open\":true}").statusCode())
                .isEqualTo(404);
        assertThat(send(request("/api/v1/members/" + key() + "/profile")).statusCode()).isEqualTo(404);
    }

    @Test
    void aMemberWritesTheirProfileAndOthersReadItByPublicId() throws Exception {
        switchProfiles(true);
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

        // Written in the web editor: the app is told, and keeps the formatting until it sends other words.
        var words = "자바 개발자 https://example.com";
        jdbcTemplate.update("UPDATE member_bios SET content_doc = ? WHERE user_id = ?", "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\","
                + "\"content\":[{\"type\":\"text\",\"text\":\"" + words + "\",\"marks\":[{\"type\":\"bold\"}]}]}]}", userId("appbio-writer"));
        assertThat((Boolean) JsonPath.read(appCall("GET", "/api/v1/me/bio", writer, null).body(), "$.rich")).isTrue();
        assertThat((Boolean) JsonPath.read(appCall("PUT", "/api/v1/me/bio", writer, "{\"content\":\"" + words + "\",\"open\":true}").body(), "$.rich")).isTrue();
        assertThat((String) JsonPath.read(send(request(profile)).body(), "$.html")).contains("<strong>");
        assertThat((Boolean) JsonPath.read(appCall("PUT", "/api/v1/me/bio", writer, "{\"content\":\"새 글\",\"open\":true}").body(), "$.rich")).isFalse();
        assertThat((String) JsonPath.read(send(request(profile)).body(), "$.html")).isNull();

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
