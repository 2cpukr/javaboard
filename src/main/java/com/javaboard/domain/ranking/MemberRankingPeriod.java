package com.javaboard.domain.ranking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;

/** A finished week or month that was counted ({@code member_ranking_periods}, V76), even when nobody scored. */
@Entity
@Table(name = "member_ranking_periods", uniqueConstraints =
        @UniqueConstraint(name = "uq_member_ranking_periods", columnNames = {"period_type", "period_start"}))
public class MemberRankingPeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "period_type", nullable = false, length = 10)
    private RankingPeriod periodType;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MemberRankingPeriod() {
    }

    public MemberRankingPeriod(RankingPeriod periodType, LocalDate periodStart) {
        this.periodType = periodType;
        this.periodStart = periodStart;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public RankingPeriod getPeriodType() { return periodType; }
    public LocalDate getPeriodStart() { return periodStart; }
}
