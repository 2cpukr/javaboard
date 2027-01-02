package com.javaboard.domain.banner;

import jakarta.persistence.*;

import java.time.Instant;

/** What the statistics screen shows of a deleted banner, whose daily counts are kept ({@code deleted_banners}). */
@Entity
@Table(name = "deleted_banners")
public class DeletedBanner {

    /** The id the banner had. */
    @Id
    @Column(name = "banner_id")
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "group_name", nullable = false, length = 100)
    private String groupName;

    @Enumerated(EnumType.STRING)
    @Column(name = "banner_type", nullable = false, length = 20)
    private BannerType type;

    @Column(name = "deleted_at", nullable = false)
    private Instant deletedAt;

    protected DeletedBanner() {
    }

    public DeletedBanner(Banner banner, Instant deletedAt) {
        this.id = banner.getId();
        this.name = banner.getName();
        this.groupName = banner.groupAt(deletedAt).getName();
        this.type = banner.getType();
        this.deletedAt = deletedAt;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getGroupName() { return groupName; }
    public BannerType getType() { return type; }
    public Instant getDeletedAt() { return deletedAt; }
}
