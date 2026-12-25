package com.javaboard.domain.errorlog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;

/**
 * The requests of one client address on one day (storage time zone) for addresses without any page (404) or for pages
 * its account may not open (403), the admin area's apart from the site's (V47, V137 {@code not_found_logs}): how many,
 * the last path and browser, first and last time. Written by adding the counts kept in memory ({@code NotFoundCounter}).
 */
@Entity
@Table(name = "not_found_logs", uniqueConstraints =
        @UniqueConstraint(name = "uq_not_found_logs_ip_day",
                columnNames = {"ip_address", "seen_on", "status", "admin_area"}))
public class NotFoundLog {

    public static final int MAX_PATH = 300;
    public static final int MAX_USER_AGENT = 300;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ip_address", nullable = false, updatable = false, length = 45)
    private String ipAddress;

    @Column(name = "seen_on", nullable = false, updatable = false)
    private LocalDate seenOn;

    /** 404 or 403. */
    @Column(nullable = false, updatable = false)
    private int status;

    @Column(name = "admin_area", nullable = false, updatable = false)
    private boolean adminArea;

    @Column(name = "hit_count", nullable = false)
    private long hitCount;

    @Column(name = "last_path", nullable = false, length = MAX_PATH)
    private String lastPath;

    @Column(name = "user_agent", length = MAX_USER_AGENT)
    private String userAgent;

    @Column(name = "first_seen_at", nullable = false, updatable = false)
    private Instant firstSeenAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    protected NotFoundLog() {
    }

    public NotFoundLog(String ipAddress, LocalDate seenOn, int status, boolean adminArea, long hitCount, String lastPath,
                       String userAgent, Instant firstSeenAt, Instant lastSeenAt) {
        this.ipAddress = ipAddress;
        this.seenOn = seenOn;
        this.status = status;
        this.adminArea = adminArea;
        this.hitCount = hitCount;
        this.lastPath = lastPath;
        this.userAgent = userAgent;
        this.firstSeenAt = firstSeenAt;
        this.lastSeenAt = lastSeenAt;
    }

    public Long getId() { return id; }
    public String getIpAddress() { return ipAddress; }
    public LocalDate getSeenOn() { return seenOn; }
    public int getStatus() { return status; }
    public boolean isAdminArea() { return adminArea; }
    public long getHitCount() { return hitCount; }
    public String getLastPath() { return lastPath; }
    public String getUserAgent() { return userAgent; }
    public Instant getFirstSeenAt() { return firstSeenAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
}
