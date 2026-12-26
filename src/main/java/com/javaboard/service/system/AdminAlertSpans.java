package com.javaboard.service.system;

import com.javaboard.domain.system.AdminAlert;
import com.javaboard.repository.system.AdminAlertRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** The time an admin alert tells of, so the screen it links to shows only what caused it ({@link AdminAlertLink#ID}). */
@Component
public class AdminAlertSpans {

    /** What is told of is written before the alert is. */
    private static final Duration BEFORE = Duration.ofSeconds(10);
    /** An alert keeps quiet for a day at most before it tells of what happened meanwhile. */
    private static final Duration QUIET_AT_MOST = Duration.ofDays(1);

    /** An alert's key and title, and when what it tells of happened: after {@code after}, not after {@code until}. */
    public record Span(long id, String key, String title, Instant after, Instant until) {
    }

    private final AdminAlertRepository alerts;

    public AdminAlertSpans(AdminAlertRepository alerts) {
        this.alerts = alerts;
    }

    /**
     * Alert {@code id} when it is of {@code kind}. It also tells of what happened since the alert before it of the same
     * key, which had told already of what came before.
     */
    @Transactional(readOnly = true)
    public Optional<Span> of(String kind, long id) {
        return alerts.findById(id).filter(alert -> alert.getKind().equals(kind)).map(alert -> {
            var first = alert.getFirstAt();
            var before = alerts.findFirstByKindAndAlertKeyAndLastAtBeforeOrderByLastAtDesc(kind, alert.getAlertKey(), first)
                    .map(AdminAlert::getLastAt).filter(last -> last.isAfter(first.minus(QUIET_AT_MOST)));
            return new Span(id, alert.getAlertKey(), alert.getTitle(), before.orElse(first.minus(BEFORE)), alert.getLastAt());
        });
    }
}
