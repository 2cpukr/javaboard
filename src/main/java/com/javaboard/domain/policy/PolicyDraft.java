package com.javaboard.domain.policy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * The text an administrator is working on for a policy document (V112 {@code policy_drafts}): one per document,
 * overwritten on each save, seen only by administrators until it is published ({@link PolicyVersion}).
 */
@Entity
@Table(name = "policy_drafts")
public class PolicyDraft {

    @Id
    @Column(name = "policy_id", length = 40)
    private String policyId;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PolicyDraft() {
    }

    public PolicyDraft(String policyId, String content) {
        this.policyId = policyId;
        this.content = content;
    }

    public void change(String content) {
        this.content = content;
    }

    @PrePersist
    @PreUpdate
    protected void onSave() {
        updatedAt = Instant.now();
    }

    public String getPolicyId() { return policyId; }
    public String getContent() { return content; }
    public Instant getUpdatedAt() { return updatedAt; }
}
