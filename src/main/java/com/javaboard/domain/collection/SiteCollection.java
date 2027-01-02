package com.javaboard.domain.collection;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * The site's one 모음 (V129, one since V225): members' posts picked by its managers ({@link SiteCollectionManager}), at
 * {@value #PATH}. Its look, posts and pictures are those of its {@link PostCollection}, which has no member.
 */
@Entity
@Table(name = "site_collections", uniqueConstraints =
        @UniqueConstraint(name = "uk_site_collections_collection", columnNames = "collection_id"))
public class SiteCollection {

    /** Its address. */
    public static final String PATH = "/moum/";
    /** Its title until someone names it. */
    private static final String FIRST_TITLE = "회원들이 남긴 좋은 글";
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

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SiteCollection() {
    }

    public SiteCollection(PostCollection collection) {
        this.collection = collection;
        this.title = FIRST_TITLE;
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

    public Long getId() { return id; }
    public PostCollection getCollection() { return collection; }
    public String getTitle() { return title; }
    public String getIntro() { return intro; }
}
