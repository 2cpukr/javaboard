package com.javaboard.domain.analytics;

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
 * Requests of one User-Agent from one address on one day (V152 {@code user_agent_ip_stats}); counts
 * are only ever added to. {@code agentHash} is that of {@link UserAgentDailyStat}.
 */
@Entity
@Table(name = "user_agent_ip_stats", uniqueConstraints =
        @UniqueConstraint(name = "uk_user_agent_ip_stats", columnNames = {"agent_hash", "stat_date", "ip_address"}))
public class UserAgentIpStat {

    public static final int MAX_ADDRESS = 45;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stat_date", nullable = false, updatable = false)
    private LocalDate statDate;

    @Column(name = "agent_hash", nullable = false, updatable = false, length = 64)
    private String agentHash;

    @Column(name = "ip_address", nullable = false, updatable = false, length = MAX_ADDRESS)
    private String ipAddress;

    @Column(name = "request_count", nullable = false)
    private Long requestCount;

    @Column(name = "blocked_count", nullable = false)
    private Long blockedCount;

    @Column(name = "first_seen_at", nullable = false, updatable = false)
    private Instant firstSeenAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    protected UserAgentIpStat() {
    }

    public UserAgentIpStat(LocalDate statDate, String agentHash, String ipAddress, long requestCount, long blockedCount,
                           Instant firstSeenAt, Instant lastSeenAt) {
        this.statDate = statDate;
        this.agentHash = agentHash;
        this.ipAddress = ipAddress;
        this.requestCount = requestCount;
        this.blockedCount = blockedCount;
        this.firstSeenAt = firstSeenAt;
        this.lastSeenAt = lastSeenAt;
    }

    public String getIpAddress() { return ipAddress; }
}
