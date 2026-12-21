package com.javaboard.service.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ServiceTimeZoneTest {

    private final SiteSettingRepository repository = mock(SiteSettingRepository.class);

    @Test
    void parsesZoneIdsAndRefusesEverythingElse() {
        assertThat(ServiceTimeZone.parse(" Asia/Seoul ")).contains(ZoneId.of("Asia/Seoul"));
        assertThat(ServiceTimeZone.parse("UTC")).contains(ZoneId.of("UTC"));
        assertThat(ServiceTimeZone.parse("+09:00")).contains(ZoneId.of("+09:00"));
        assertThat(ServiceTimeZone.parse("KST")).isEmpty();
        assertThat(ServiceTimeZone.parse("Mars/Olympus")).isEmpty();
        assertThat(ServiceTimeZone.parse("")).isEmpty();
        assertThat(ServiceTimeZone.parse(null)).isEmpty();
    }

    @Test
    void usesTheDefaultWhenTheSettingIsMissingOrInvalid() {
        var timeZone = new ServiceTimeZone(new SettingCache(repository, Duration.ZERO));
        when(repository.findById(ServiceTimeZone.KEY)).thenReturn(Optional.empty());
        assertThat(timeZone.zone()).isEqualTo(ServiceTimeZone.DEFAULT);

        when(repository.findById(ServiceTimeZone.KEY)).thenReturn(Optional.of(setting("not a zone")));
        assertThat(timeZone.zone()).isEqualTo(ServiceTimeZone.DEFAULT);
    }

    @Test
    void theZoneIsReadOnceUntilEvicted() {
        var timeZone = new ServiceTimeZone(new SettingCache(repository, Duration.ofMinutes(1)));
        when(repository.findById(ServiceTimeZone.KEY)).thenReturn(Optional.of(setting("UTC")));
        assertThat(timeZone.zone()).isEqualTo(ZoneId.of("UTC"));
        assertThat(timeZone.zone()).isEqualTo(ZoneId.of("UTC"));
        verify(repository, times(1)).findById(ServiceTimeZone.KEY);

        when(repository.findById(ServiceTimeZone.KEY)).thenReturn(Optional.of(setting("America/New_York")));
        timeZone.evict();
        assertThat(timeZone.zone()).isEqualTo(ZoneId.of("America/New_York"));
    }

    @Test
    void displayTimeFormatsInTheServiceZoneNotTheServerZone() {
        var timeZone = new ServiceTimeZone(new SettingCache(repository, Duration.ZERO));
        var displayTime = new DisplayTime(timeZone);
        var instant = Instant.parse("2026-12-04T15:30:00Z");

        when(repository.findById(ServiceTimeZone.KEY)).thenReturn(Optional.of(setting("UTC")));
        assertThat(displayTime.format(instant)).isEqualTo("2026-12-04 15:30:00");
        when(repository.findById(ServiceTimeZone.KEY)).thenReturn(Optional.of(setting("Asia/Seoul")));
        assertThat(displayTime.format(instant)).isEqualTo("2026-12-05 00:30:00");
        assertThat(displayTime.format(null)).isNull();
    }

    private static SiteSetting setting(String value) {
        return new SiteSetting(ServiceTimeZone.KEY, value, "STRING", null);
    }
}
