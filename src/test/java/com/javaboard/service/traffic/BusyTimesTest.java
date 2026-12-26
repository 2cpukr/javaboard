package com.javaboard.service.traffic;

import com.javaboard.config.SpareConnections;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** What the site settings make of busy times. */
class BusyTimesTest {

    private final SiteSettingRepository settings = mock(SiteSettingRepository.class);
    private final SpareConnections.InTurn pool = mock(SpareConnections.InTurn.class);
    private BusyTimes times;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = mock(DataSource.class);
        when(dataSource.unwrap(SpareConnections.InTurn.class)).thenReturn(pool);
        when(settings.findById(any())).thenReturn(Optional.empty());
        times = new BusyTimes(dataSource, new SettingCache(settings, Duration.ZERO));
    }

    private void set(String key, String value) {
        when(settings.findById(key)).thenReturn(Optional.of(new SiteSetting(key, value, "NUMBER", "")));
    }

    @Test
    void theDefaultsAreFiveSecondsAndSixtyWhileBusy() {
        assertThat(times.visitorCopyAge()).isEqualTo(Duration.ofSeconds(5));
        assertThat(times.searches(5)).isEqualTo(5);
        when(pool.pressed()).thenReturn(true);
        assertThat(times.visitorCopyAge()).isEqualTo(Duration.ofSeconds(60));
        assertThat(times.searches(5)).isEqualTo(1);
        assertThat(times.searches(0)).as("no limit otherwise").isEqualTo(1);
        assertThat(times.readings()).singleElement().satisfies(reading -> assertThat(reading.busy()).isTrue());
    }

    @Test
    void busyTimesNeverShortenTheAgeNorRaiseTheSearches() {
        set(BusyTimes.CALM_SECONDS_KEY, "30");
        set(BusyTimes.BUSY_SECONDS_KEY, "0");
        set(BusyTimes.BUSY_SEARCHES_KEY, "8");
        when(pool.pressed()).thenReturn(true);
        assertThat(times.visitorCopyAge()).isEqualTo(Duration.ofSeconds(30));
        assertThat(times.searches(5)).isEqualTo(5);
        set(BusyTimes.BUSY_SEARCHES_KEY, "0");
        assertThat(times.searches(5)).as("0: as in quiet times").isEqualTo(5);
    }
}
