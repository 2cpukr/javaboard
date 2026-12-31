package com.javaboard.domain.attacklog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;

/**
 * The requests of one client address on one day (storage time zone) that looked like one kind of attack (V205
 * {@code attack_logs}): how many, the last one and its browser, first and last time. Written by adding the counts kept
 * in memory ({@code AttackCounter}).
 */
@Entity
@Table(name = "attack_logs", uniqueConstraints =
        @UniqueConstraint(name = "uq_attack_logs_ip_day", columnNames = {"ip_address", "seen_on", "kind"}))
public class AttackLog {

    public static final int MAX_REQUEST = 300;
    public static final int MAX_USER_AGENT = 300;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ip_address", nullable = false, updatable = false, length = 45)
    private String ipAddress;

    @Column(name = "seen_on", nullable = false, updatable = false)
    private LocalDate seenOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private AttackKind kind;

    @Column(name = "hit_count", nullable = false)
    private long hitCount;

    /** The path and the one parameter (or header) with the attack in it. */
    @Column(name = "last_request", nullable = false, length = MAX_REQUEST)
    private String lastRequest;

    @Column(name = "user_agent", length = MAX_USER_AGENT)
    private String userAgent;

    @Column(name = "first_seen_at", nullable = false, updatable = false)
    private Instant firstSeenAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    protected AttackLog() {
    }

    public AttackLog(String ipAddress, LocalDate seenOn, AttackKind kind, long hitCount, String lastRequest,
                     String userAgent, Instant firstSeenAt, Instant lastSeenAt) {
        this.ipAddress = ipAddress;
        this.seenOn = seenOn;
        this.kind = kind;
        this.hitCount = hitCount;
        this.lastRequest = lastRequest;
        this.userAgent = userAgent;
        this.firstSeenAt = firstSeenAt;
        this.lastSeenAt = lastSeenAt;
    }

    public Long getId() { return id; }
    public String getIpAddress() { return ipAddress; }
    public LocalDate getSeenOn() { return seenOn; }
    public AttackKind getKind() { return kind; }
    public long getHitCount() { return hitCount; }
    public String getLastRequest() { return lastRequest; }
    public String getUserAgent() { return userAgent; }
    public Instant getFirstSeenAt() { return firstSeenAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
}
