package com.javaboard.domain.logo;

import com.javaboard.domain.common.ShownForPeriod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A logo ({@code site_logos}) shown in the site's header instead of its own while active and inside its period; or, in one
 * row at most, the picture of the site's own logo ({@link #isOwn()}), shown while no other is.
 */
@Entity
@Table(name = "site_logos")
public class SiteLogo implements ShownForPeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "image_file", nullable = false, length = 64)
    private String imageFile;

    /** What a phone shows instead; {@code null}: the same picture. */
    @Column(name = "phone_image_file", length = 64)
    private String phoneImageFile;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "is_own", nullable = false)
    private Boolean own = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public SiteLogo() {
    }

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Its name on the admin screen, its picture, the one for phones ({@code null}: the same), and when it shows ({@code null}: open). */
    public void show(String name, String imageFile, String phoneImageFile, Instant startsAt, Instant endsAt, boolean active) {
        this.name = name;
        this.imageFile = imageFile;
        this.phoneImageFile = phoneImageFile;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.active = active;
    }

    /** The same with one picture for every screen (site repositories call this). */
    public void show(String name, String imageFile, Instant startsAt, Instant endsAt, boolean active) {
        show(name, imageFile, null, startsAt, endsAt, active);
    }

    /** The pictures of the site's own logo, which has no period and is always on. */
    public void showAsOwn(String imageFile, String phoneImageFile) {
        show("기본 로고", imageFile, phoneImageFile, null, null, true);
        own = true;
    }

    /** Switches it on or off; false when it was so already. */
    public boolean turn(boolean on) {
        boolean changed = isActive() != on;
        active = on;
        return changed;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getImageFile() { return imageFile; }
    public String getPhoneImageFile() { return phoneImageFile; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public boolean isOwn() { return Boolean.TRUE.equals(own); }
    public boolean isActive() { return Boolean.TRUE.equals(active); }
}
