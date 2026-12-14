package com.javaboard.domain.attachment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/**
 * How many files and bytes a member uploaded on one day (V54 {@code upload_usage}, the day in the storage time zone):
 * web editor images and post attachments, whether or not they stay in a post. Written only by
 * {@code UploadUsageRepository} updates and this first row.
 */
@Entity
@Table(name = "upload_usage", uniqueConstraints = @UniqueConstraint(name = "uk_upload_usage_day",
        columnNames = {"user_id", "usage_date"}))
public class UploadUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "usage_date", nullable = false, updatable = false)
    private LocalDate usageDate;

    @Column(name = "upload_count", nullable = false)
    private int uploadCount;

    @Column(name = "upload_bytes", nullable = false)
    private long uploadBytes;

    protected UploadUsage() {
    }

    /** The day's first uploads. */
    public UploadUsage(Long userId, LocalDate usageDate, int count, long bytes) {
        this.userId = userId;
        this.usageDate = usageDate;
        this.uploadCount = count;
        this.uploadBytes = bytes;
    }

    public Long getUserId() {
        return userId;
    }

    public LocalDate getUsageDate() {
        return usageDate;
    }

    public int getUploadCount() {
        return uploadCount;
    }

    public long getUploadBytes() {
        return uploadBytes;
    }
}
