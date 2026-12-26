package com.javaboard.domain.ratelimit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * A client went over a request limit (V82 {@code rate_limit_logs}, kept apart from the security log): once each time it
 * goes over, not for every request refused afterwards. The limit, the address, the member (when signed in), when it ends
 * by itself, how many requests were refused until then,
 * what sent them and what they asked for are kept; partitioned by month on PostgreSQL and dropped after {@code log.rate_limit_retention_months}.
 */
@Entity
@Table(name = "rate_limit_logs")
public class RateLimitLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private RateLimitArea area;

    @Column(name = "ip_address", nullable = false, updatable = false, length = 45)
    private String ipAddress;

    @Column(name = "user_id", updatable = false)
    private Long userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** When the client is let in again by itself; {@link #createdAt} when it was not held off, null in older records. */
    @Column(name = "blocked_until", updatable = false)
    private Instant blockedUntil;

    /** Requests refused until then, added to now and then; null in older records. */
    @Column(name = "refused_count", updatable = false)
    private Long refusedCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "agent_kind", updatable = false, length = 20)
    private AgentKind agentKind;

    @Column(name = "agent_name", updatable = false, length = 60)
    private String agentName;

    /** The User-Agents, one per line after how many requests had it (V149); null in older records or without any. */
    @Column(name = "user_agents", updatable = false, length = 2000)
    private String userAgents;

    /** The paths asked for, like {@link #userAgents}, without query strings. */
    @Column(updatable = false, length = 2000)
    private String paths;

    protected RateLimitLog() {
    }

    /** Held off for {@code block} (zero: only recorded), by a client of this kind and name. */
    public RateLimitLog(RateLimitArea area, String ipAddress, Long userId, Duration block, AgentKind agentKind, String agentName,
                        String userAgents, String paths) {
        // Milliseconds, as the counts added later find the row by it too.
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        this.area = area;
        this.ipAddress = ipAddress;
        this.userId = userId;
        this.blockedUntil = createdAt.plus(block);
        this.refusedCount = 0L;
        this.agentKind = agentKind;
        this.agentName = agentName;
        this.userAgents = userAgents;
        this.paths = paths;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public RateLimitArea getArea() { return area; }
    public String getIpAddress() { return ipAddress; }
    public Long getUserId() { return userId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getBlockedUntil() { return blockedUntil; }
    public Long getRefusedCount() { return refusedCount; }
    public AgentKind getAgentKind() { return agentKind; }
    public String getAgentName() { return agentName; }
    public String getUserAgents() { return userAgents; }
    public String getPaths() { return paths; }
}
