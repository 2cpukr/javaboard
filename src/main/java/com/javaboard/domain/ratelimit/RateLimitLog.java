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

import java.time.Instant;

/**
 * A client went over a request limit (V82 {@code rate_limit_logs}, kept apart from the security log): once each time it
 * goes over, not for every request refused afterwards. Only the limit, the address and the member (when signed in) are
 * kept; partitioned by month on PostgreSQL and dropped after {@code log.rate_limit_retention_months}.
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

    protected RateLimitLog() {
    }

    public RateLimitLog(RateLimitArea area, String ipAddress, Long userId) {
        this.area = area;
        this.ipAddress = ipAddress;
        this.userId = userId;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public RateLimitArea getArea() { return area; }
    public String getIpAddress() { return ipAddress; }
    public Long getUserId() { return userId; }
    public Instant getCreatedAt() { return createdAt; }
}
