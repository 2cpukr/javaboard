package com.javaboard.service.mail;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MailSettingsTest {

    /** Settings with the given saved screen values (no SMTP password). */
    private static MailSettings settings(Map<String, String> saved) {
        var repository = mock(SiteSettingRepository.class);
        when(repository.findById(anyString())).thenAnswer(call -> Optional.ofNullable(saved.get((String) call.getArgument(0)))
                .map(value -> new SiteSetting(call.getArgument(0), value, "STRING", "")));
        return new MailSettings(new SettingCache(repository), "", Duration.ZERO);
    }

    private static MailSettings settings(String host, String from, String siteUrl) {
        return settings(Map.of(MailSettings.HOST_KEY, host, MailSettings.FROM_KEY, from, MailSettings.SITE_URL_KEY, siteUrl));
    }

    @Test
    void mailIsOnOnlyWithAHostASenderAndASiteAddress() {
        var on = settings("smtp.example.test", "Javaboard <no-reply@example.test>", "https://board.example.test/");
        assertThat(on.configured()).isTrue();
        assertThat(on.server().orElseThrow().link("/login")).isEqualTo("https://board.example.test/login");
        assertThat(settings("", "no-reply@example.test", "https://board.example.test").configured()).isFalse();
        assertThat(settings("smtp.example.test", "not an address", "https://board.example.test").configured()).isFalse();
        assertThat(settings("smtp.example.test", "no-reply@example.test", "").configured()).isFalse();
        assertThat(settings(Map.of()).configured()).as("nothing saved: no mail, whatever the environment").isFalse();
        assertThat(on.hasPassword()).isFalse();
    }

    @Test
    void theSavedValuesAreUsedWithPort587AndStarttlsByDefault() {
        var server = settings(Map.of(MailSettings.HOST_KEY, "SMTP.Mail.Example.Test",
                MailSettings.PORT_KEY, "465", MailSettings.SECURITY_KEY, "ssl", MailSettings.USERNAME_KEY, "sender",
                MailSettings.FROM_KEY, "보내는이 <sender@example.test>", MailSettings.SITE_URL_KEY, "https://saved.example.test/"))
                .server().orElseThrow();
        assertThat(server.host()).isEqualTo("smtp.mail.example.test");
        assertThat(server.port()).isEqualTo(465);
        assertThat(server.security()).isEqualTo(MailSecurity.SSL);
        assertThat(server.username()).isEqualTo("sender");
        assertThat(server.link("/x")).isEqualTo("https://saved.example.test/x");
        var defaults = settings(Map.of(MailSettings.HOST_KEY, "smtp.example.test", MailSettings.FROM_KEY,
                "no-reply@example.test", MailSettings.SITE_URL_KEY, "https://board.example.test", MailSettings.PORT_KEY, "0"))
                .server().orElseThrow();
        assertThat(defaults.port()).isEqualTo(587);
        assertThat(defaults.security()).isEqualTo(MailSecurity.STARTTLS);
    }

    @Test
    void theSiteAddressIsAnHttpOriginWithoutAPath() {
        assertThat(MailSettings.siteUrl("HTTPS://board.example.test:8443//")).isEqualTo("https://board.example.test:8443");
        assertThat(MailSettings.siteUrl("http://127.0.0.1:8080")).isEqualTo("http://127.0.0.1:8080");
        for (var bad : new String[]{"board.example.test", "ftp://board.example.test", "https://board.example.test/forum",
                "https://user@board.example.test", "https://board.example.test?x=1", "javascript:alert(1)"}) {
            assertThat(MailSettings.siteUrl(bad)).as(bad).isNull();
        }
    }
}
