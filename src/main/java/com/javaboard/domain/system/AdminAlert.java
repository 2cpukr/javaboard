package com.javaboard.domain.system;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Something an administrator should look at (V80 {@code admin_alerts}), shown until one confirms it. A repeat of an
 * open alert of the same kind and key is counted on it ({@link #repeat}).
 */
@Entity
@Table(name = "admin_alerts")
public class AdminAlert {

    public static final int MAX_KIND = 30;
    public static final int MAX_KEY = 200;
    public static final int MAX_TITLE = 200;
    public static final int MAX_MESSAGE = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "kind", nullable = false, updatable = false, length = MAX_KIND)
    private String kind;

    @Column(name = "alert_key", nullable = false, updatable = false, length = MAX_KEY)
    private String alertKey;

    @Column(name = "title", nullable = false, updatable = false, length = MAX_TITLE)
    private String title;

    @Column(name = "message", length = MAX_MESSAGE)
    private String message;

    @Column(name = "occurrences", nullable = false)
    private int occurrences;

    @Column(name = "first_at", nullable = false, updatable = false)
    private Instant firstAt;

    @Column(name = "last_at", nullable = false)
    private Instant lastAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    protected AdminAlert() {
    }

    public AdminAlert(String kind, String alertKey, String title, String message, Instant at) {
        this.kind = cut(kind, MAX_KIND);
        this.alertKey = cut(alertKey, MAX_KEY);
        this.title = cut(title, MAX_TITLE);
        this.message = cut(message, MAX_MESSAGE);
        this.occurrences = 1;
        this.firstAt = at;
        this.lastAt = at;
    }

    /** The same thing happened again before anyone confirmed it. */
    public void repeat(String message, Instant at) {
        this.message = cut(message, MAX_MESSAGE);
        this.occurrences++;
        this.lastAt = at;
    }

    public void confirm(Instant at) {
        this.confirmedAt = at;
    }

    public static String cut(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }

    public Long getId() {
        return id;
    }

    public String getKind() {
        return kind;
    }

    public String getAlertKey() {
        return alertKey;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public int getOccurrences() {
        return occurrences;
    }

    public Instant getFirstAt() {
        return firstAt;
    }

    public Instant getLastAt() {
        return lastAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }
}
