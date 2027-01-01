package com.javaboard.service.mail;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Which ways the mails may go: the chosen ones whose key the server has, and the other server alone until one is chosen. */
class MailRoutesTest {

    private static final MailKeys RESEND_ONLY = new MailKeys("fake-key", "", "fake-login", "", "", "fake-password");

    private static MailRoutes routes(Map<String, String> chosen) {
        var saved = new HashMap<>(Map.of(MailSettings.HOST_KEY, "smtp.example.test", MailSettings.FROM_KEY, "no-reply@example.test",
                MailSettings.SITE_URL_KEY, "https://board.example.test"));
        saved.putAll(chosen);
        var repository = mock(SiteSettingRepository.class);
        when(repository.findById(anyString())).thenAnswer(call -> Optional.ofNullable(saved.get((String) call.getArgument(0)))
                .map(value -> new SiteSetting(call.getArgument(0), value, "STRING", "")));
        var cache = new SettingCache(repository, Duration.ZERO);
        return new MailRoutes(cache, new MailSettings(cache), RESEND_ONLY);
    }

    @Test
    void aSiteThatChoseNothingKeepsItsOwnServer() {
        assertThat(routes(Map.of()).routes()).singleElement().satisfies(route -> {
            assertThat(route.server().host()).isEqualTo("smtp.example.test");
            assertThat(route.password()).isEqualTo("fake-password");
            assertThat(route.toString()).doesNotContain("fake");
        });
    }

    @Test
    void oneWithoutItsKeyIsPassedOver() {
        assertThat(routes(Map.of(MailRoutes.FIRST_KEY, "brevo", MailRoutes.SECOND_KEY, "resend")).routes())
                .extracting(MailRoute::provider).containsExactly(MailProvider.RESEND);
        assertThat(routes(Map.of(MailRoutes.FIRST_KEY, "brevo")).available()).isFalse();
        assertThat(routes(Map.of(MailRoutes.FIRST_KEY, "resend", MailSettings.FROM_KEY, "")).available()).as("no sender").isFalse();
    }

    @Test
    void theSameOneTwiceIsOne() {
        assertThat(routes(Map.of(MailRoutes.FIRST_KEY, "resend", MailRoutes.SECOND_KEY, "resend")).chosen()).containsExactly(MailProvider.RESEND);
    }
}
