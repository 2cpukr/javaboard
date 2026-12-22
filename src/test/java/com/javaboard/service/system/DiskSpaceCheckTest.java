package com.javaboard.service.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** The disk space check raises its admin alert. */
class DiskSpaceCheckTest {

    private final AdminAlerts alerts = mock(AdminAlerts.class);

    @Test
    void aDiskShortOfSpaceIsToldOnceAndAnAmpleOneNot(@TempDir Path folder) {
        assertThat(new DiskSpaceCheck(folder, folder.resolve("missing/banners"), () -> 0, alerts).check()).isEmpty();
        verify(alerts, never()).raise(any(), any(), any(), any());

        var low = new DiskSpaceCheck(folder, folder.resolve("missing/banners"), () -> 101, alerts).check();
        assertThat(low).isNotEmpty();
        verify(alerts, times(low.size())).raise(eq(DiskSpaceCheck.KIND), startsWith("disk:"), eq("디스크 공간 부족"), any());
    }
}
