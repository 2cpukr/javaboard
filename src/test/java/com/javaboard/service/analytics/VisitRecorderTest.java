package com.javaboard.service.analytics;

import com.javaboard.service.visitor.VisitorIdentity;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A visitor already written for the day (by another server, or before this one restarted) is told apart as "already
 * counted", not as an error: otherwise the visitor is never remembered and every page tries the write again.
 */
class VisitRecorderTest extends WebIntegrationTest {

    @Autowired
    private VisitRecorder recorder;

    @Test
    void aVisitorWrittenBeforeIsAlreadyCounted() {
        var day = LocalDate.of(2026, 12, 14);
        var visitor = new VisitorIdentity("visit-recorder-test-key", null);

        assertThat(recorder.record(day, visitor)).isTrue();
        assertThat(recorder.record(day, visitor)).isFalse();
        assertThat(recorder.record(day.plusDays(1), visitor)).isTrue();
    }
}
