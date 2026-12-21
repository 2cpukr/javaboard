package com.javaboard.service.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The disk space and database connection watches raise their admin alerts. */
class OperationsWatchTest {

    private final AdminAlerts alerts = mock(AdminAlerts.class);

    @Test
    void aDiskShortOfSpaceIsToldOnceAndAnAmpleOneNot(@TempDir Path folder) {
        assertThat(new DiskSpaceCheck(folder, folder.resolve("missing/banners"), () -> 0, alerts).check()).isEmpty();
        verify(alerts, never()).raise(any(), any(), any(), any());

        var low = new DiskSpaceCheck(folder, folder.resolve("missing/banners"), () -> 101, alerts).check();
        assertThat(low).isNotEmpty();
        verify(alerts, times(low.size())).raise(eq(DiskSpaceCheck.KIND), startsWith("disk:"), eq("디스크 공간 부족"), any());
    }

    @Test
    void requestsWaitingForAConnectionForAMinuteRaiseOncePerSpell() {
        var gauge = mock(DatabasePoolGauge.class);
        var watch = new DatabasePoolWatch(gauge, alerts, () -> Duration.ofMinutes(1));
        var start = Instant.parse("2026-12-20T00:00:00Z");
        var waiting = Optional.of(new DatabasePoolGauge.Usage(10, 10, 3));
        when(gauge.usage()).thenReturn(waiting);

        watch.check(start);
        watch.check(start.plusSeconds(40));
        verify(alerts, never()).raise(any(), any(), any(), any());
        watch.check(start.plusSeconds(60));
        watch.check(start.plusSeconds(80));
        verify(alerts, times(1)).raise(eq(DatabasePoolWatch.KIND), eq("db-pool"), eq("DB 연결 부족"), any());

        when(gauge.usage()).thenReturn(Optional.of(new DatabasePoolGauge.Usage(2, 10, 0)));
        watch.check(start.plusSeconds(100));
        when(gauge.usage()).thenReturn(waiting);
        watch.check(start.plusSeconds(120));
        watch.check(start.plusSeconds(170));
        verify(alerts, times(1)).raise(eq(DatabasePoolWatch.KIND), any(), any(), any());
        watch.check(start.plusSeconds(180));
        verify(alerts, times(2)).raise(eq(DatabasePoolWatch.KIND), any(), any(), any());
    }
}
