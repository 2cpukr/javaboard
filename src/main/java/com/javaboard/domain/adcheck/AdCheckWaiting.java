package com.javaboard.domain.adcheck;

import com.javaboard.domain.report.ReportTarget;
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

/**
 * A post or comment no AI has looked at, because the day's limit was reached or none answered (V203
 * {@code ad_check_waiting}); only its number, gone once it was looked at.
 */
@Entity
@Table(name = "ad_check_waiting", uniqueConstraints =
        @UniqueConstraint(name = "uk_ad_check_waiting", columnNames = {"target_type", "target_id"}))
public class AdCheckWaiting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, updatable = false, length = 10)
    private ReportTarget targetType;

    @Column(name = "target_id", nullable = false, updatable = false)
    private Long targetId;

    /** How often it was asked about since it waits: what no AI answers goes behind the others. */
    @Column(nullable = false)
    private int tries;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AdCheckWaiting() {
    }

    public AdCheckWaiting(ReportTarget targetType, Long targetId, Instant now) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public ReportTarget getTargetType() { return targetType; }
    public Long getTargetId() { return targetId; }
    public int getTries() { return tries; }
}
