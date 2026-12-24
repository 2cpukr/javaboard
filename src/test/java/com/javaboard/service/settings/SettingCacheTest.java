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

/** Every settings class reads through {@link SettingCache}: one query until the setting is saved or evicted. */
class SettingCacheTest {

    private static final String KEY = AdminListSettings.PAGE_SIZE_KEY;

    private final SiteSettingRepository repository = mock(SiteSettingRepository.class);

    @Test
    void aSettingIsReadOnceUntilItIsSavedOrEvicted() {
        var cache = new SettingCache(repository, Duration.ofMinutes(1));
        var settings = new AdminListSettings(cache);
        stored("30");
        assertThat(settings.pageSize()).isEqualTo(30);
        stored("50");
        assertThat(settings.pageSize()).isEqualTo(30);
        verify(repository, times(1)).findById(KEY);

        cache.onSaved(new SiteSettingChangedEvent("site.title"));
        assertThat(settings.pageSize()).as("another setting was saved").isEqualTo(30);
        cache.onSaved(new SiteSettingChangedEvent(KEY));
        assertThat(settings.pageSize()).isEqualTo(50);

        stored("70");
        settings.evict();
        assertThat(settings.pageSize()).isEqualTo(70);
    }

    @Test
    void aZeroTtlReadsEveryTime() {
        var settings = new AdminListSettings(new SettingCache(repository, Duration.ZERO));
        stored("30");
        settings.pageSize();
        settings.pageSize();
        verify(repository, times(2)).findById(KEY);
    }

    private void stored(String value) {
        when(repository.findById(KEY)).thenReturn(Optional.of(new SiteSetting(KEY, value, "NUMBER", null)));
    }
}
