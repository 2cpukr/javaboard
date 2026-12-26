package com.javaboard.domain.analytics;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/** Requests of one User-Agent on one day (V21 {@code user_agent_daily_stats}); counts are only ever added to. */
@Entity
@Table(name = "user_agent_daily_stats", uniqueConstraints =
        @UniqueConstraint(name = "uk_user_agent_daily_stats", columnNames = {"stat_date", "agent_hash"}))
public class UserAgentDailyStat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stat_date", nullable = false, updatable = false)
    private LocalDate statDate;

    @Column(name = "agent_hash", nullable = false, updatable = false, length = 64)
    private String agentHash;

    @Column(name = "user_agent", nullable = false, updatable = false, length = 300)
    private String userAgent;

    @Column(name = "request_count", nullable = false)
    private Long requestCount;

    @Column(name = "blocked_count", nullable = false)
    private Long blockedCount;

    protected UserAgentDailyStat() {
    }

    public UserAgentDailyStat(LocalDate statDate, String agentHash, String userAgent, long requestCount, long blockedCount) {
        this.statDate = statDate;
        this.agentHash = agentHash;
        this.userAgent = userAgent;
        this.requestCount = requestCount;
        this.blockedCount = blockedCount;
    }

    public Long getId() { return id; }
    public LocalDate getStatDate() { return statDate; }
    public String getAgentHash() { return agentHash; }
    public String getUserAgent() { return userAgent; }
    public long getRequestCount() { return requestCount; }
    public long getBlockedCount() { return blockedCount; }
}
