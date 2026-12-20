package com.javaboard.service.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SiteLanguageTest {

    private final SiteSettingRepository repository = mock(SiteSettingRepository.class);

    @Test
    void acceptsLanguageTagsInTheirNormalForm() {
        assertThat(SiteLanguage.parse("ko")).contains("ko");
        assertThat(SiteLanguage.parse(" en ")).contains("en");
        assertThat(SiteLanguage.parse("EN-us")).contains("en-US");
        assertThat(SiteLanguage.parse("zh-Hant-TW")).contains("zh-Hant-TW");
    }

    @Test
    void refusesWhatIsNotALanguageTag() {
        assertThat(SiteLanguage.parse("ko_KR")).isEmpty();
        assertThat(SiteLanguage.parse("korean")).isEmpty();
        assertThat(SiteLanguage.parse("xx")).isEmpty();
        assertThat(SiteLanguage.parse("ko\"><script>")).isEmpty();
        assertThat(SiteLanguage.parse(" ")).isEmpty();
        assertThat(SiteLanguage.parse(null)).isEmpty();
    }

    @Test
    void usesTheDefaultWhenTheSettingIsMissingOrInvalid() {
        var language = new SiteLanguage(new SettingCache(repository), Duration.ZERO);
        when(repository.findById(SiteLanguage.KEY)).thenReturn(Optional.empty());
        assertThat(language.tag()).isEqualTo("ko");

        when(repository.findById(SiteLanguage.KEY)).thenReturn(Optional.of(setting("not a language")));
        assertThat(language.tag()).isEqualTo("ko");
    }

    @Test
    void theTagIsReadOnceUntilEvicted() {
        var language = new SiteLanguage(new SettingCache(repository), Duration.ofMinutes(1));
        when(repository.findById(SiteLanguage.KEY)).thenReturn(Optional.of(setting("en")));
        assertThat(language.tag()).isEqualTo("en");
        assertThat(language.tag()).isEqualTo("en");
        verify(repository, times(1)).findById(SiteLanguage.KEY);

        when(repository.findById(SiteLanguage.KEY)).thenReturn(Optional.of(setting("ja")));
        language.evict();
        assertThat(language.tag()).isEqualTo("ja");
    }

    private static SiteSetting setting(String value) {
        return new SiteSetting(SiteLanguage.KEY, value, "STRING", null);
    }
}
