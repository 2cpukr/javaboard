package com.javaboard.domain.security;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "access_blocks",
    uniqueConstraints = @UniqueConstraint(name = "uq_access_block", columnNames = {"block_type", "block_value"})
)
public class AccessBlock {

    /** {@code block_type} of an IPv4 address or range, stored as {@code a.b.c.d/prefix} (network address). */
    public static final String TYPE_IP = "IP";

    /** {@code block_type} of an email domain members may not use, stored in ASCII (punycode), lower case. */
    public static final String TYPE_EMAIL_DOMAIN = "EMAIL_DOMAIN";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "block_type", nullable = false, length = 20)
    private String blockType; // TYPE_IP, TYPE_EMAIL_DOMAIN

    @Column(name = "block_value", nullable = false, length = 100)
    private String blockValue;

    @Column(length = 255)
    private String reason;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AccessBlock() {
    }

    public AccessBlock(String blockType, String blockValue, String reason, Instant expiresAt) {
        this.blockType = blockType;
        this.blockValue = blockValue;
        this.reason = reason;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public String getBlockType() { return blockType; }
    public String getBlockValue() { return blockValue; }
    public String getReason() { return reason; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }

    public void setReason(String reason) { this.reason = reason; }

    /** Changes what is blocked, why and until when ({@code null}: no end). */
    public void change(String blockValue, String reason, Instant expiresAt) {
        this.blockValue = blockValue;
        this.reason = reason;
        this.expiresAt = expiresAt;
    }

    /** Whether the block applies at {@code now} (no end, or the end is still ahead). */
    public boolean activeAt(Instant now) {
        return expiresAt == null || expiresAt.isAfter(now);
    }
}
