package com.javaboard.domain.policy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One publication of a policy document (V112 {@code policy_versions}). It takes effect at {@code effectiveAt}: until
 * then it is scheduled ({@code promotedAt} empty); once its text is the official one ({@code site_settings}) it is
 * promoted; when the next version takes effect it is retired, an earlier version administrators may read or delete.
 * {@code publishedBy} is the administrator's username, empty for the text that was official before versions were kept.
 */
@Entity
@Table(name = "policy_versions")
public class PolicyVersion {

    public static final int MAX_PUBLISHED_BY = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_id", nullable = false, updatable = false, length = 40)
    private String policyId;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "content_length", nullable = false)
    private int contentLength;

    @Column(name = "effective_at", nullable = false, updatable = false)
    private Instant effectiveAt;

    @Column(name = "promoted_at")
    private Instant promotedAt;

    @Column(name = "retired_at")
    private Instant retiredAt;

    @Column(name = "published_by", updatable = false, length = MAX_PUBLISHED_BY)
    private String publishedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PolicyVersion() {
    }

    public PolicyVersion(String policyId, String content, Instant effectiveAt, String publishedBy) {
        this.policyId = policyId;
        this.content = content;
        this.contentLength = content.length();
        this.effectiveAt = effectiveAt;
        this.publishedBy = publishedBy;
    }

    /** The text that was official before versions were kept: in effect since it was last saved. */
    public static PolicyVersion earlier(String policyId, String content, Instant since) {
        var version = new PolicyVersion(policyId, content, since, null);
        version.promotedAt = since;
        return version;
    }

    /** A typo fixed in the official text: same version, same day it took effect. */
    public void correct(String content) {
        this.content = content;
        this.contentLength = content.length();
    }

    public void promote(Instant at) {
        promotedAt = at;
    }

    public void retire(Instant at) {
        retiredAt = at;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public boolean scheduled() { return promotedAt == null; }
    public boolean retired() { return retiredAt != null; }

    public Long getId() { return id; }
    public String getPolicyId() { return policyId; }
    public String getContent() { return content; }
    public int getContentLength() { return contentLength; }
    public Instant getEffectiveAt() { return effectiveAt; }
    public Instant getPromotedAt() { return promotedAt; }
    public Instant getRetiredAt() { return retiredAt; }
    public String getPublishedBy() { return publishedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
