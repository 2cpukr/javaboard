package com.javaboard.domain.emergency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One emergency alert sent (V87 {@code emergency_alert_sends}): its {@code dedupeKey} is unique, so the same event is
 * sent once even from several servers; how many recipients it went to and how many sends failed.
 */
@Entity
@Table(name = "emergency_alert_sends")
public class EmergencyAlertSend {

    public static final int MAX_KIND = 40;
    public static final int MAX_KEY = 200;
    public static final int MAX_TITLE = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "kind", nullable = false, updatable = false, length = MAX_KIND)
    private String kind;

    @Column(name = "dedupe_key", nullable = false, updatable = false, unique = true, length = MAX_KEY)
    private String dedupeKey;

    @Column(name = "title", nullable = false, updatable = false, length = MAX_TITLE)
    private String title;

    @Column(name = "recipients", nullable = false)
    private int recipients;

    @Column(name = "failures", nullable = false)
    private int failures;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected EmergencyAlertSend() {
    }

    public EmergencyAlertSend(String kind, String dedupeKey, String title, int recipients) {
        this.kind = cut(kind, MAX_KIND);
        this.dedupeKey = cut(dedupeKey, MAX_KEY);
        this.title = cut(title, MAX_TITLE);
        this.recipients = recipients;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public void sent(int failures) {
        this.failures = failures;
    }

    private static String cut(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    public Long getId() {
        return id;
    }

    public String getKind() {
        return kind;
    }

    public String getTitle() {
        return title;
    }

    public int getRecipients() {
        return recipients;
    }

    public int getFailures() {
        return failures;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
