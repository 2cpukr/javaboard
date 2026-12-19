package com.javaboard.domain.marketing;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * A member a marketing mailing could not reach (V72 {@code marketing_failures}), with why; deleted with the mailing.
 * Members it reached are only counted.
 */
@Entity
@Table(name = "marketing_failures")
public class MarketingFailure {

    /** The longest reason kept. */
    public static final int REASON_LENGTH = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = REASON_LENGTH)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MarketingFailure() {
    }

    public MarketingFailure(Long campaignId, Long userId, String reason) {
        this.campaignId = campaignId;
        this.userId = userId;
        this.reason = reason.length() > REASON_LENGTH ? reason.substring(0, REASON_LENGTH) : reason;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getCampaignId() { return campaignId; }
    public Long getUserId() { return userId; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
