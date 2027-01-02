package com.javaboard.domain.banner;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * One banner of a {@link BannerGroup} ({@code banners}): an uploaded image with an optional link, or an AdSense unit.
 * It is shown while active and inside its period ({@code starts_at}..{@code ends_at}, either open), to the visitors
 * its {@link BannerDevice} names. The fields of the other type are kept empty.
 */
@Entity
@Table(name = "banners")
public class Banner {

    /** The share of a banner nobody chose one for: as much as the others like it. */
    public static final int EVEN_SHARE = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "banner_group_id", nullable = false)
    private BannerGroup group;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "banner_type", nullable = false, length = 20)
    private BannerType type;

    @Column(name = "image_file", length = 64)
    private String imageFile;

    @Column(name = "image_alt", length = 200)
    private String imageAlt;

    @Column(name = "link_url", length = 500)
    private String linkUrl;

    @Column(name = "open_in_new_window", nullable = false)
    private Boolean openInNewWindow = false;

    @Column(name = "adsense_client", length = 40)
    private String adsenseClient;

    @Column(name = "adsense_slot", length = 20)
    private String adsenseSlot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BannerDevice device = BannerDevice.ALL;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    /** How often it shows among the banners that take turns with it: its part of all their shares together. */
    @Column(name = "show_share", nullable = false)
    private Integer share = EVEN_SHARE;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Banner() {
    }

    public Banner(BannerGroup group, String name) {
        this.group = group;
        this.name = name;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Where and when it is shown. */
    public void place(BannerGroup group, String name, BannerDevice device, Instant startsAt, Instant endsAt,
                      int sortOrder, int share, boolean active) {
        this.group = group;
        this.name = name;
        this.device = device;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.sortOrder = sortOrder;
        this.share = share;
        this.active = active;
    }

    /** Switches it on or off; false when it was so already. */
    public boolean turn(boolean on) {
        boolean changed = isActive() != on;
        active = on;
        return changed;
    }

    /** Makes it an image banner; the AdSense fields are cleared. */
    public void showImage(String imageFile, String imageAlt, String linkUrl, boolean openInNewWindow) {
        this.type = BannerType.IMAGE;
        this.imageFile = imageFile;
        this.imageAlt = imageAlt;
        this.linkUrl = linkUrl;
        this.openInNewWindow = openInNewWindow;
        this.adsenseClient = null;
        this.adsenseSlot = null;
    }

    /** Makes it an AdSense unit; the image fields are cleared. */
    public void showAdSense(String client, String slot) {
        this.type = BannerType.ADSENSE;
        this.adsenseClient = client;
        this.adsenseSlot = slot;
        this.imageFile = null;
        this.imageAlt = null;
        this.linkUrl = null;
        this.openInNewWindow = false;
    }

    /** Active and inside its period at {@code now}. */
    public boolean isShowingAt(Instant now) {
        return isActive() && (startsAt == null || !now.isBefore(startsAt)) && (endsAt == null || now.isBefore(endsAt));
    }

    /** Showing at {@code now}, and so is its group. */
    public boolean isOnSiteAt(Instant now) {
        return group.isShowingAt(now) && isShowingAt(now);
    }

    /** The same banner in another group, with a picture file of its own ({@code null} for an AdSense unit). */
    public Banner copyTo(BannerGroup other, String imageFile) {
        var copy = new Banner(other, name);
        copy.place(other, name, device, startsAt, endsAt, sortOrder, share, isActive());
        if (type == BannerType.IMAGE) {
            copy.showImage(imageFile, imageAlt, linkUrl, isOpenInNewWindow());
        } else {
            copy.showAdSense(adsenseClient, adsenseSlot);
        }
        return copy;
    }

    /** Puts it in another group, as it is. */
    public void moveTo(BannerGroup other) {
        group = other;
    }

    public Long getId() { return id; }
    public BannerGroup getGroup() { return group; }
    public String getName() { return name; }
    public BannerType getType() { return type; }
    public String getImageFile() { return imageFile; }
    public String getImageAlt() { return imageAlt; }
    public String getLinkUrl() { return linkUrl; }
    public boolean isOpenInNewWindow() { return Boolean.TRUE.equals(openInNewWindow); }
    public String getAdsenseClient() { return adsenseClient; }
    public String getAdsenseSlot() { return adsenseSlot; }
    public BannerDevice getDevice() { return device; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public int getSortOrder() { return sortOrder; }
    public int getShare() { return share; }
    public boolean isActive() { return Boolean.TRUE.equals(active); }
    public Instant getCreatedAt() { return createdAt; }
}
