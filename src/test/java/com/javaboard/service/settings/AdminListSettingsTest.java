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

class AdminListSettingsTest {

    private final SiteSettingRepository repository = mock(SiteSettingRepository.class);

    @Test
    void thePageSizeIsReadOnceUntilEvicted() {
        var settings = new AdminListSettings(new SettingCache(repository), Duration.ofMinutes(1));
        when(repository.findById(AdminListSettings.PAGE_SIZE_KEY)).thenReturn(Optional.of(setting("30")));
        assertThat(settings.pageSize()).isEqualTo(30);
        assertThat(settings.pageSize()).isEqualTo(30);
        verify(repository, times(1)).findById(AdminListSettings.PAGE_SIZE_KEY);

        when(repository.findById(AdminListSettings.PAGE_SIZE_KEY)).thenReturn(Optional.of(setting("50")));
        settings.evict();
        assertThat(settings.pageSize()).isEqualTo(50);
    }

    @Test
    void aZeroTtlReadsEveryTime() {
        var settings = new AdminListSettings(new SettingCache(repository), Duration.ZERO);
        when(repository.findById(AdminListSettings.PAGE_SIZE_KEY)).thenReturn(Optional.of(setting("30")));
        settings.pageSize();
        settings.pageSize();
        verify(repository, times(2)).findById(AdminListSettings.PAGE_SIZE_KEY);
    }

    private static SiteSetting setting(String value) {
        return new SiteSetting(AdminListSettings.PAGE_SIZE_KEY, value, "NUMBER", null);
    }
}
