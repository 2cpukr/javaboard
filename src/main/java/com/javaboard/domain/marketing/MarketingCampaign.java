package com.javaboard.domain.marketing;

import com.javaboard.domain.member.MarketingChannel;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * A marketing mailing (V72 {@code marketing_campaigns}): a title and web editor body sent at {@code sendAt} by one way
 * ({@link MarketingChannel}) to the members of an audience who receive marketing that way. It is sent member by member
 * in id order: {@code lastUserId} is the last member done, so a stopped server carries on where it was. Only counts
 * are kept for those reached; failures are rows of their own ({@link MarketingFailure}). {@code unsubscribeKey} keys
 * the links of this mailing ({@code MarketingLinks}). An administrator may take back what a finished mailing sent
 * (V81 회수: {@code recallRequestedAt}, then the queue removes it and sets {@code recalledAt}, counting
 * {@code recalledCount}). A notice ({@link MarketingKind#NOTICE}, V99) is taken back the same way once its period
 * ends ({@code expiresAt}).
 */
@Entity
@Table(name = "marketing_campaigns")
public class MarketingCampaign {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MarketingKind kind = MarketingKind.MARKETING;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MarketingChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MarketingAudience audience;

    @Column(name = "min_level")
    private Integer minLevel;

    @Column(name = "group_id")
    private Long groupId;

    @Column(name = "sender_id")
    private Long senderId;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "content_doc", nullable = false, columnDefinition = "TEXT")
    private String contentDoc;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MarketingStatus status = MarketingStatus.SCHEDULED;

    @Column(name = "send_at", nullable = false)
    private Instant sendAt;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "last_user_id", nullable = false)
    private Long lastUserId = 0L;

    @Column(name = "sent_count", nullable = false)
    private Integer sentCount = 0;

    @Column(name = "failed_count", nullable = false)
    private Integer failedCount = 0;

    @Column(name = "unsubscribe_key", nullable = false, length = 64)
    private String unsubscribeKey;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "recall_requested_at")
    private Instant recallRequestedAt;

    @Column(name = "recalled_at")
    private Instant recalledAt;

    @Column(name = "recalled_count", nullable = false)
    private Integer recalledCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MarketingCampaign() {
    }

    public MarketingCampaign(MarketingChannel channel, MarketingAudience audience, Integer minLevel, Long groupId,
                             Long senderId, String title, String content, String contentDoc, Instant sendAt,
                             String unsubscribeKey) {
        this.channel = channel;
        this.audience = audience;
        this.minLevel = minLevel;
        this.groupId = groupId;
        this.senderId = senderId;
        this.title = title;
        this.content = content;
        this.contentDoc = contentDoc;
        this.sendAt = sendAt;
        this.unsubscribeKey = unsubscribeKey;
    }

    /** A notice (공지) that members stop seeing at {@code expiresAt} ({@code null}: kept). */
    public static MarketingCampaign notice(MarketingChannel channel, MarketingAudience audience, Integer minLevel,
                                           Long groupId, String title, String content, String contentDoc,
                                           Instant sendAt, Instant expiresAt, String unsubscribeKey) {
        var campaign = new MarketingCampaign(channel, audience, minLevel, groupId, null, title, content, contentDoc,
                sendAt, unsubscribeKey);
        campaign.kind = MarketingKind.NOTICE;
        campaign.expiresAt = expiresAt;
        return campaign;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Canceled before it started; false when it already started or ended. */
    public boolean cancel() {
        if (status != MarketingStatus.SCHEDULED) {
            return false;
        }
        status = MarketingStatus.CANCELED;
        finishedAt = Instant.now();
        return true;
    }

    /** Whether what it sent can be asked back: it ended after sending to someone and was not asked back before. */
    public boolean recallable() {
        return recallable(status, sentCount, recallRequestedAt);
    }

    /** {@link #recallable()} from a list row's values. */
    public static boolean recallable(MarketingStatus status, int sentCount, Instant recallRequestedAt) {
        return (status == MarketingStatus.DONE || status == MarketingStatus.STOPPED) && sentCount > 0
                && recallRequestedAt == null;
    }

    /** Asks the queue to take back what it sent; false when {@link #recallable()} is not. */
    public boolean requestRecall() {
        if (!recallable()) {
            return false;
        }
        recallRequestedAt = Instant.now();
        return true;
    }

    /** A notice whose period has ended at {@code now}: members no longer see it. */
    public boolean expired(Instant now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }

    /** Asked back and the queue has not finished taking it back yet. */
    public boolean recalling() {
        return recallRequestedAt != null && recalledAt == null;
    }

    public Long getId() { return id; }
    public MarketingKind getKind() { return kind; }
    public boolean isNotice() { return kind == MarketingKind.NOTICE; }
    public Instant getExpiresAt() { return expiresAt; }
    public MarketingChannel getChannel() { return channel; }
    public MarketingAudience getAudience() { return audience; }
    public Integer getMinLevel() { return minLevel; }
    public Long getGroupId() { return groupId; }
    public Long getSenderId() { return senderId; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public String getContentDoc() { return contentDoc; }
    public MarketingStatus getStatus() { return status; }
    public Instant getSendAt() { return sendAt; }
    public Instant getClaimedAt() { return claimedAt; }
    public Long getLastUserId() { return lastUserId; }
    public Integer getSentCount() { return sentCount; }
    public Integer getFailedCount() { return failedCount; }
    public String getUnsubscribeKey() { return unsubscribeKey; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public Instant getRecallRequestedAt() { return recallRequestedAt; }
    public Instant getRecalledAt() { return recalledAt; }
    public Integer getRecalledCount() { return recalledCount; }
    public Instant getCreatedAt() { return createdAt; }
}
