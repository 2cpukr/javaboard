package com.javaboard.controller.app;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.member.icon.MemberIconService;
import com.javaboard.service.member.icon.MemberIconSettings;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nickname icons in the member app, with the web's rules: 404 while administrators have them off, an upload is
 * redrawn and shown as the author's icon, a file that is not a picture is 400, and the member can take it
 * away. Usernames start with "appicon-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppIconTest extends BoardWebTest {

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private MemberIconSettings settings;

    @Autowired
    private MemberIconService icons;

    @BeforeAll
    void seed() {
        members(Map.of("appicon-writer", "앱아이콘쓴이", "appicon-banned", "앱아이콘금지"));
    }

    private void switchIcons(boolean on) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", String.valueOf(on),
                MemberIconSettings.ENABLED_KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(MemberIconSettings.ENABLED_KEY));
    }

    @AfterEach
    void backOn() {
        switchIcons(true);
    }

    private static List<Part> file(byte[] content, String type) {
        return List.of(new Part("file", "icon", type, content));
    }

    @Test
    void whileAdministratorsHaveIconsOffThereIsNone() throws Exception {
        switchIcons(false);
        var token = appToken("appicon-writer", PASSWORD);
        assertThat(appCall("GET", "/api/v1/me/icon", token, null).statusCode()).isEqualTo(404);
        assertThat(appMultipart("POST", "/api/v1/me/icon", token, file(png(40, 20), "image/png")).statusCode())
                .isEqualTo(404);
        assertThat(appCall("DELETE", "/api/v1/me/icon", token, null).statusCode()).isEqualTo(404);
    }

    @Test
    void aMemberAnAdministratorTookIconsAwayFromIsToldSo() throws Exception {
        var token = appToken("appicon-banned", PASSWORD);
        assertThat((Object) JsonPath.read(appCall("GET", "/api/v1/me/icon", token, null).body(), "$.banned")).isNull();
        icons.ban(Long.valueOf(userId("appicon-banned")), true);
        assertThat((String) JsonPath.read(appCall("GET", "/api/v1/me/icon", token, null).body(), "$.banned"))
                .isEqualTo("관리자가 아이콘 사용을 막았습니다.");
        var refused = appMultipart("POST", "/api/v1/me/icon", token, file(png(40, 20), "image/png"));
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(403);
        assertThat(refused.body()).contains("관리자가 아이콘 사용을 막았습니다.");
    }

    @Test
    void aMemberUploadsAndRemovesTheirIcon() throws Exception {
        var token = appToken("appicon-writer", PASSWORD);
        var mine = appCall("GET", "/api/v1/me/icon", token, null);
        assertThat(mine.statusCode()).as(mine.body()).isEqualTo(200);
        assertThat((Object) JsonPath.read(mine.body(), "$.iconUrl")).isNull();
        assertThat((Integer) JsonPath.read(mine.body(), "$.height")).isEqualTo(20);
        assertThat((Integer) JsonPath.read(mine.body(), "$.maxWidth")).isEqualTo(80);
        assertThat((Integer) JsonPath.read(mine.body(), "$.maxKb")).isEqualTo(20 * 1024);

        var refused = appMultipart("POST", "/api/v1/me/icon", token, file("not a picture".getBytes(), "image/png"));
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
        assertThat(refused.body()).contains("PNG, JPEG, GIF, WebP");

        var saved = appMultipart("POST", "/api/v1/me/icon", token, file(png(300, 50), "image/png"));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        String url = JsonPath.read(saved.body(), "$.iconUrl");
        assertThat(url).matches("/level-icons/[0-9a-f]{32}\\.png");
        assertThat((String) JsonPath.read(appCall("GET", "/api/v1/me/profile", token, null).body(), "$.profile.iconUrl"))
                .isEqualTo(url);

        var removed = appCall("DELETE", "/api/v1/me/icon", token, null);
        assertThat(removed.statusCode()).as(removed.body()).isEqualTo(200);
        assertThat((Object) JsonPath.read(removed.body(), "$.iconUrl")).isNull();
    }
}
