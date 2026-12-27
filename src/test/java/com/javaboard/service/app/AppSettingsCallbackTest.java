package com.javaboard.service.app;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The app address an SNS sign-in in the app's browser ends at ({@code app.sign_in_callback}). */
class AppSettingsCallbackTest {

    @Test
    void appAddressesAndHttpsAreAcceptedBlankMeansTheDefault() {
        assertThat(AppSettings.normalizeCallback(" javaboard://auth ")).contains("javaboard://auth");
        assertThat(AppSettings.normalizeCallback("kr.example.board://sign-in/done")).contains("kr.example.board://sign-in/done");
        assertThat(AppSettings.normalizeCallback("https://example.com/app/auth")).contains("https://example.com/app/auth");
        assertThat(AppSettings.normalizeCallback("")).contains("");
    }

    @Test
    void plainHttpScriptsQueriesAndNonAddressesAreRefused() {
        for (var value : new String[] {"http://example.com/auth", "javascript://x", "data://x", "file:///etc",
                "javaboard://auth?x=1", "javaboard://auth#x", "javaboard:auth", "Javaboard://auth", "javaboard://"}) {
            assertThat(AppSettings.normalizeCallback(value)).as(value).isEqualTo(Optional.empty());
        }
    }

    @Test
    void anAndroidPackageIsAnApplicationIdOrBlank() {
        assertThat(AppSettings.normalizePackage(" kr.twocpu.app_2 ")).contains("kr.twocpu.app_2");
        assertThat(AppSettings.normalizePackage("")).contains("");
        for (var value : new String[] {"app", "kr..app", "kr.1app", "kr.app;end", "kr.app#x", "kr app"}) {
            assertThat(AppSettings.normalizePackage(value)).as(value).isEqualTo(Optional.empty());
        }
    }
}
