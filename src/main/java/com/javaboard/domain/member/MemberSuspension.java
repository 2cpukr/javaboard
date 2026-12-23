package com.javaboard.domain.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Why an administrator blocked a member and until when (V124), for administrators only: a row only while the member is
 * {@code BLOCKED}. Kept out of {@link User} so reading a member never reads it.
 */
@Entity
@Table(name = "member_suspensions")
public class MemberSuspension {

    public static final int REASON_LENGTH = 255;

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = REASON_LENGTH)
    private String reason;

    /** The end of the last blocked day; {@code null} for no end. */
    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MemberSuspension() {
    }

    public MemberSuspension(Long userId, String reason, Instant expiresAt) {
        this.userId = userId;
        change(reason, expiresAt);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public final void change(String reason, Instant expiresAt) {
        this.reason = reason;
        this.expiresAt = expiresAt;
    }

    /** Whether the block has run out at {@code now}. */
    public boolean endedAt(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    public Long getUserId() { return userId; }
    public String getReason() { return reason; }
    public Instant getExpiresAt() { return expiresAt; }
}
