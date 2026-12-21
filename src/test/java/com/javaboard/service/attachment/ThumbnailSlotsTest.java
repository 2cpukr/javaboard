package com.javaboard.service.attachment;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Only as many smaller copies as the setting allows are made at once; 0 means the number of CPUs. */
class ThumbnailSlotsTest {

    @Test
    void anUploadPastTheLimitWaitsAndThenGoesWithoutACopy() throws Exception {
        var settings = mock(SiteSettingRepository.class);
        when(settings.findById(ThumbnailSlots.KEY))
                .thenReturn(Optional.of(new SiteSetting(ThumbnailSlots.KEY, "1", "NUMBER", "")));
        var slots = new ThumbnailSlots(new SettingCache(settings, Duration.ZERO), Duration.ofMillis(100));
        assertThat(slots.limit()).isEqualTo(1);

        var started = new CountDownLatch(1);
        var finish = new CountDownLatch(1);
        var busy = new Thread(() -> slots.run(() -> {
            started.countDown();
            try {
                finish.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "first";
        }));
        busy.start();
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(slots.run(() -> "second")).isEmpty();
        finish.countDown();
        busy.join(5000);
        assertThat(slots.run(() -> "third")).contains("third");
    }

    @Test
    void zeroMeansTheNumberOfCpus() {
        var slots = new ThumbnailSlots(new SettingCache(mock(SiteSettingRepository.class), Duration.ZERO), Duration.ofMillis(100));
        assertThat(slots.limit()).isEqualTo(Math.max(1, Runtime.getRuntime().availableProcessors()));
    }
}
