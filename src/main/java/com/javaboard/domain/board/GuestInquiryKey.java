package com.javaboard.domain.board;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * The password a visitor chose for a 상담 문의 (V105 {@code guest_inquiry_keys}), kept only as a hash, so they can find,
 * change or delete it later with the contact they gave. Goes with the question.
 */
@Entity
@Table(name = "guest_inquiry_keys")
public class GuestInquiryKey {

    @Id
    @Column(name = "article_id")
    private Long articleId;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected GuestInquiryKey() {
    }

    public GuestInquiryKey(Long articleId, String passwordHash) {
        this.articleId = articleId;
        this.passwordHash = passwordHash;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getArticleId() { return articleId; }
    public String getPasswordHash() { return passwordHash; }
}
