package com.javaboard.domain.collection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/** A 모음 관리자 (V225): a member who looks after the site's 모음 with the others. They stay an ordinary member. */
@Entity
@Table(name = "site_collection_managers", uniqueConstraints =
        @UniqueConstraint(name = "uk_site_collection_managers_user", columnNames = "user_id"))
public class SiteCollectionManager {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SiteCollectionManager() {
    }

    public SiteCollectionManager(Long userId) {
        this.userId = userId;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Instant getCreatedAt() { return createdAt; }
}
