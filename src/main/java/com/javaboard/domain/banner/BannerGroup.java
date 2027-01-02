package com.javaboard.domain.banner;

import com.javaboard.domain.common.ShowingStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A group of banners shown together ({@code banner_groups}), e.g. "메인 상단 광고", in every {@link BannerSlot} it is put
 * in, on each kind of screen apart ({@link BannerSpot}). The code is fixed once created. A place is one group's alone
 * at a time ({@code BannerGroupPlaces}), but those put in one together before that was so stay there.
 */
@Entity
@Table(name = "banner_groups")
public class BannerGroup {

    /** By their first slot as {@link BannerSlot} lists them, those that are put in none last. */
    public static final Comparator<BannerGroup> BY_PLACE = Comparator.comparingInt(group ->
            group.getSlots().stream().findFirst().map(BannerSlot::ordinal).orElse(Integer.MAX_VALUE));

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 255)
    private String description;

    /** At least one when it is made; none once it was taken off the last one, and then its banners show nowhere. */
    @ElementCollection
    @CollectionTable(name = "banner_group_slots", joinColumns = @JoinColumn(name = "banner_group_id"))
    private Set<BannerSpot> spots = new HashSet<>();

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    /** When its banners show, within which each has its own period; null for an open end. */
    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    /** The id of the group it is a copy of, until it takes that one's sold banners over ({@code BannerGroupHandover}). */
    @Column(name = "replaces_id")
    private Long replaces;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BannerGroup() {
    }

    public BannerGroup(String code, String name, String description, Collection<BannerSpot> spots, boolean active) {
        this.code = code;
        change(name, description, spots, active);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void change(String name, String description, Collection<BannerSpot> spots, boolean active) {
        this.name = name;
        this.description = description;
        var wanted = BannerSpot.each(spots);
        this.spots.retainAll(wanted);
        this.spots.addAll(wanted);
        this.active = active;
    }

    /** When its banners show; either end may be open ({@code null}). */
    public void showFrom(Instant startsAt, Instant endsAt) {
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    /** Waits to take over from the group with this id; {@code null} for none. */
    public void replace(Long group) {
        replaces = group;
    }

    /** Active and inside its period at {@code now}. */
    public boolean isShowingAt(Instant now) {
        return statusAt(now) == ShowingStatus.LIVE;
    }

    public ShowingStatus statusAt(Instant now) {
        return ShowingStatus.of(isActive(), startsAt, endsAt, now);
    }

    /** Whether both show at some time from {@code now} on, each being active. */
    public boolean showsAlong(BannerGroup other, Instant now) {
        return isActive() && other.isActive() && endsAfter(now) && other.endsAfter(now)
                && (other.startsAt == null || endsAfter(other.startsAt)) && (startsAt == null || other.endsAfter(startsAt));
    }

    /** Whether it shows on in one of the other's places when that one's period ends, both being active. */
    public boolean goesOnFrom(BannerGroup other) {
        return isActive() && other.endsAt != null && (startsAt == null || !startsAt.isAfter(other.endsAt)) && endsAfter(other.endsAt)
                && spots.stream().anyMatch(other.spots::contains);
    }

    private boolean endsAfter(Instant time) {
        return endsAt == null || time.isBefore(endsAt);
    }

    /** Switches it on or off; false when it was so already. */
    public boolean turn(boolean on) {
        boolean changed = isActive() != on;
        active = on;
        return changed;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    /** Where it shows, on which screens, as {@link BannerSlot} lists them. */
    public List<BannerSpot> getSpots() { return spots.stream().sorted().toList(); }
    /** Where it shows on any screen. */
    public List<BannerSlot> getSlots() { return spots.stream().map(BannerSpot::slot).distinct().sorted().toList(); }
    public boolean showsIn(BannerSlot slot) { return spots.stream().anyMatch(spot -> spot.slot() == slot); }
    public boolean showsIn(BannerSlot slot, BannerScreen screen) { return spots.contains(new BannerSpot(slot, screen)); }
    public boolean isActive() { return Boolean.TRUE.equals(active); }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public Long getReplaces() { return replaces; }
    public Instant getCreatedAt() { return createdAt; }
}
