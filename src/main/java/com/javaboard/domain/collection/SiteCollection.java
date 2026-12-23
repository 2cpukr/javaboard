package com.javaboard.domain.collection;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * A 사이트 모음 (V129): members' posts picked by its manager, at {@code /site-collections/<key>}. Its key, look, posts and
 * pictures are those of its {@link PostCollection}, which has no member. A manager has one at most.
 */
@Entity
@Table(name = "site_collections", uniqueConstraints = {
        @UniqueConstraint(name = "uk_site_collections_collection", columnNames = "collection_id"),
        @UniqueConstraint(name = "uk_site_collections_manager", columnNames = "manager_id")})
public class SiteCollection {

    public static final int TITLE_LENGTH = 60;
    public static final int INTRO_LENGTH = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "collection_id", nullable = false, updatable = false)
    private PostCollection collection;

    @Column(nullable = false, length = TITLE_LENGTH)
    private String title;

    @Column(nullable = false, length = INTRO_LENGTH)
    private String intro = "";

    @Column(name = "manager_id")
    private Long managerId;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SiteCollection() {
    }

    public SiteCollection(PostCollection collection, String title, int sortOrder) {
        this.collection = collection;
        this.title = title;
        this.sortOrder = sortOrder;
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

    public void name(String title, String intro) {
        this.title = title;
        this.intro = intro;
    }

    /** {@code null} for nobody. */
    public void assign(Long managerId) {
        this.managerId = managerId;
    }

    public void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public boolean isManagedBy(Long userId) {
        return managerId != null && managerId.equals(userId);
    }

    public String path() {
        return "/site-collections/" + collection.getPublicKey();
    }

    public Long getId() { return id; }
    public PostCollection getCollection() { return collection; }
    public String getTitle() { return title; }
    public String getIntro() { return intro; }
    public Long getManagerId() { return managerId; }
    public int getSortOrder() { return sortOrder; }
}
