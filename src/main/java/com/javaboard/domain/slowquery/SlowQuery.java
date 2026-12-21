package com.javaboard.domain.slowquery;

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
 * One statement that the database cancelled or that took long (V109 {@code slow_query_logs}): how long it took, where
 * it ran (a request's method and path without the query string, or a scheduled job), the signed-in account or none,
 * and the statement's text without its values (cut to the column lengths by the caller). {@code createdAt} is when
 * the statement ended, not when the row was written. {@code userId} becomes null when the member is purged.
 */
@Entity
@Table(name = "slow_query_logs")
public class SlowQuery {

    public static final int MAX_ORIGIN = 300;
    public static final int MAX_STATEMENT = 2000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 20)
    private SlowQueryKind kind;

    @Column(name = "duration_ms", nullable = false, updatable = false)
    private long durationMs;

    @Column(name = "origin", nullable = false, updatable = false, length = MAX_ORIGIN)
    private String origin;

    @Column(name = "statement", nullable = false, updatable = false, length = MAX_STATEMENT)
    private String statement;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SlowQuery() {
    }

    public SlowQuery(SlowQueryKind kind, long durationMs, String origin, String statement, Long userId, Instant createdAt) {
        this.kind = kind;
        this.durationMs = durationMs;
        this.origin = origin;
        this.statement = statement;
        this.userId = userId;
        this.createdAt = createdAt;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public SlowQueryKind getKind() { return kind; }
    public long getDurationMs() { return durationMs; }
    public String getOrigin() { return origin; }
    public String getStatement() { return statement; }
    public Long getUserId() { return userId; }
    public Instant getCreatedAt() { return createdAt; }
}
