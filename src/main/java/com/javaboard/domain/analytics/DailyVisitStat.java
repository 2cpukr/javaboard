package com.javaboard.domain.analytics;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "daily_visit_stats")
public class DailyVisitStat {

    @Id
    @Column(name = "stat_date")
    private LocalDate statDate;

    @Column(name = "unique_visitors", nullable = false)
    private Long uniqueVisitors = 0L;

    @Column(name = "logged_in_visitors", nullable = false)
    private Long loggedInVisitors = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DailyVisitStat() {
    }

    public DailyVisitStat(LocalDate statDate, Long uniqueVisitors, Long loggedInVisitors) {
        this.statDate = statDate;
        this.uniqueVisitors = uniqueVisitors != null ? uniqueVisitors : 0L;
        this.loggedInVisitors = loggedInVisitors != null ? loggedInVisitors : 0L;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public LocalDate getStatDate() { return statDate; }
    public Long getUniqueVisitors() { return uniqueVisitors; }
    public Long getLoggedInVisitors() { return loggedInVisitors; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
