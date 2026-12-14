package com.javaboard.service.system;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** A queue's numbers since the server started, and how its schedule reads. */
class QueueActivityTest {

    @Test
    void keepsWritesDropsAndTheLastFailure() {
        var activity = new QueueActivity();
        assertThat(activity.status("조회수", 3)).isEqualTo(new QueueStatus("조회수", 3, 0, 0, null, null, null));

        activity.wrote(5);
        activity.dropped(2);
        activity.failed(new IllegalStateException("db down " + "x".repeat(400)));
        var status = activity.status("조회수", 1);
        assertThat(status.written()).isEqualTo(5);
        assertThat(status.dropped()).isEqualTo(2);
        assertThat(status.lastWrite()).isNotNull();
        assertThat(status.lastFailure()).isNotNull();
        assertThat(status.lastError()).startsWith("java.lang.IllegalStateException: db down").hasSize(301);
    }

    @Test
    void schedulesReadInPlainWords() {
        assertThat(SystemStatusService.every(Duration.ofSeconds(1))).isEqualTo("1초마다");
        assertThat(SystemStatusService.every(Duration.ofSeconds(90))).isEqualTo("90초마다");
        assertThat(SystemStatusService.every(Duration.ofMinutes(10))).isEqualTo("10분마다");
        assertThat(SystemStatusService.every(Duration.ofHours(6))).isEqualTo("6시간마다");
        assertThat(SystemStatusService.every(Duration.ofMillis(500))).isEqualTo("500ms마다");
    }
}
