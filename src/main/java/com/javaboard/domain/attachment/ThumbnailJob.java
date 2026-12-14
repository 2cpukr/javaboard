package com.javaboard.domain.attachment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * A picture whose smaller copy is still to be made (V58 {@code thumbnail_jobs}): it was uploaded while every copy slot
 * was busy. {@code kind} names whose file it is ({@code ThumbnailTarget}), {@code maxWidth} the board's width then.
 * Claimed and finished only by {@code ThumbnailJobRepository} updates.
 */
@Entity
@Table(name = "thumbnail_jobs", uniqueConstraints = @UniqueConstraint(name = "uk_thumbnail_jobs_file",
        columnNames = {"kind", "file_id"}))
public class ThumbnailJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 16)
    private String kind;

    @Column(name = "file_id", nullable = false, updatable = false)
    private Long fileId;

    @Column(name = "max_width", nullable = false, updatable = false)
    private int maxWidth;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ThumbnailJob() {
    }

    public ThumbnailJob(String kind, Long fileId, int maxWidth) {
        this.kind = kind;
        this.fileId = fileId;
        this.maxWidth = maxWidth;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getKind() { return kind; }
    public Long getFileId() { return fileId; }
    public int getMaxWidth() { return maxWidth; }
    public int getAttempts() { return attempts; }
    public Instant getClaimedAt() { return claimedAt; }
}
