package com.javaboard.domain.decoration;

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
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Holiday pictures ({@code site_decorations}) hung on every site page while switched on and inside their period: one behind
 * the header, pictures beside the content, or both.
 */
@Entity
@Table(name = "site_decorations")
public class SiteDecoration implements ShownForPeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "top_image", length = 64)
    private String topImage;

    /** What a phone shows at the top instead; {@code null}: the middle of the same picture. */
    @Column(name = "top_phone_image", length = 64)
    private String topPhoneImage;

    @Column(name = "left_image", length = 64)
    private String leftImage;

    @Column(name = "right_image", length = 64)
    private String rightImage;

    /** Where the left picture hangs, in pixels: down from the header, and from the content's edge (below 0: over it). {@code null}: by itself. */
    @Column(name = "left_down")
    private Integer leftDown;

    @Column(name = "left_across")
    private Integer leftAcross;

    @Column(name = "right_down")
    private Integer rightDown;

    @Column(name = "right_across")
    private Integer rightAcross;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public SiteDecoration() {
    }

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Its name on the admin screen, and when it shows ({@code null}: open). */
    public void show(String name, Instant startsAt, Instant endsAt, boolean active) {
        this.name = name;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.active = active;
    }

    /** Its pictures, each {@code null} for none. */
    public void hang(String topImage, String topPhoneImage, String leftImage, String rightImage) {
        this.topImage = topImage;
        this.topPhoneImage = topPhoneImage;
        this.leftImage = leftImage;
        this.rightImage = rightImage;
    }

    /** Where the pictures beside the content hang, each {@code null} for where there is room. */
    public void place(Integer leftDown, Integer leftAcross, Integer rightDown, Integer rightAcross) {
        this.leftDown = leftDown;
        this.leftAcross = leftAcross;
        this.rightDown = rightDown;
        this.rightAcross = rightAcross;
    }

    /** Switches it on or off; false when it was so already. */
    public boolean turn(boolean on) {
        boolean changed = isActive() != on;
        active = on;
        return changed;
    }

    /** The files of its pictures. */
    public Stream<String> images() {
        return Stream.of(topImage, topPhoneImage, leftImage, rightImage).filter(Objects::nonNull);
    }

    @Override
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getTopImage() { return topImage; }
    public String getTopPhoneImage() { return topPhoneImage; }
    public String getLeftImage() { return leftImage; }
    public String getRightImage() { return rightImage; }
    public Integer getLeftDown() { return leftDown; }
    public Integer getLeftAcross() { return leftAcross; }
    public Integer getRightDown() { return rightDown; }
    public Integer getRightAcross() { return rightAcross; }
    @Override
    public Instant getStartsAt() { return startsAt; }
    @Override
    public Instant getEndsAt() { return endsAt; }
    @Override
    public boolean isActive() { return Boolean.TRUE.equals(active); }
}
