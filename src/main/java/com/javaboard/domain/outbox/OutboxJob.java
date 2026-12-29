package com.javaboard.domain.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A message still to be sent to another server (V59 {@code outbox_jobs}): {@code kind} names the sender
 * ({@code OutboxHandler}), {@code payload} what to send. Claimed, retried and deleted only by
 * {@code OutboxJobRepository} updates.
 */
@Entity
@Table(name = "outbox_jobs", indexes = @Index(name = "idx_outbox_jobs_next_try", columnList = "next_try_at"))
public class OutboxJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 16)
    private String kind;

    @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_try_at", nullable = false)
    private Instant nextTryAt;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OutboxJob() {
    }

    public OutboxJob(String kind, String payload) {
        this(kind, payload, null);
    }

    /** Not to be sent before {@code from} (null: at once). */
    public OutboxJob(String kind, String payload, Instant from) {
        this.kind = kind;
        this.payload = payload;
        this.nextTryAt = from;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        if (nextTryAt == null) {
            nextTryAt = createdAt;
        }
    }

    public Long getId() { return id; }
    public String getKind() { return kind; }
    public String getPayload() { return payload; }
    public int getAttempts() { return attempts; }
}
