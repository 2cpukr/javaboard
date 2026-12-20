package com.javaboard.security;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The eye button of password fields (site setting login.password_reveal, on by default): the web pages load its
 * script only while it is on, and the app reads the same switch from GET /api/v1/app.
 */
class PasswordRevealTest extends WebIntegrationTest {

    private static final String SCRIPT = "/site-ui/password-reveal";

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private PasswordRevealSetting setting;

    private void switchTo(boolean on) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", String.valueOf(on),
                PasswordRevealSetting.KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(PasswordRevealSetting.KEY));
    }

    @Test
    void theSwitchDecidesTheScriptOnTheWebPagesAndTheValueForTheApp() throws Exception {
        assertThat(setting.enabled()).as("on by default").isTrue();
        try (var client = browser()) {
            assertThat(get(client, "/login").body()).contains(SCRIPT);
            assertThat(get(client, "/register").body()).contains(SCRIPT);
            assertThat(get(client, "/admin/login").body()).contains(SCRIPT);
        }
        assertThat((Boolean) JsonPath.read(send(request("/api/v1/app")).body(), "$.passwordReveal")).isTrue();

        switchTo(false);
        try (var client = browser()) {
            assertThat(get(client, "/login").body()).doesNotContain(SCRIPT);
            assertThat(get(client, "/admin/login").body()).doesNotContain(SCRIPT);
            assertThat((Boolean) JsonPath.read(send(request("/api/v1/app")).body(), "$.passwordReveal")).isFalse();
        } finally {
            switchTo(true);
        }
    }
}
