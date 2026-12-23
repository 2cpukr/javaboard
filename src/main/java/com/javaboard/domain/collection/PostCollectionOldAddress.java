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

/** An address a collection had while posts were in it: it still leads to the collection, and nobody else may take it. */
@Entity
@Table(name = "post_collection_old_addresses", uniqueConstraints =
        @UniqueConstraint(name = "uk_post_collection_old_addresses", columnNames = "address"))
public class PostCollectionOldAddress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "collection_id", nullable = false, updatable = false)
    private Long collectionId;

    @Column(nullable = false, updatable = false, length = 20)
    private String address;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PostCollectionOldAddress() {
    }

    public PostCollectionOldAddress(Long collectionId, String address) {
        this.collectionId = collectionId;
        this.address = address;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getCollectionId() { return collectionId; }
    public String getAddress() { return address; }
}
