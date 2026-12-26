package com.javaboard.domain.banner;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/** The key of {@link BannerDailyStat}: banner, day and place. */
@Embeddable
public class BannerDailyStatId implements Serializable {

    @Column(name = "banner_id", nullable = false)
    private Long bannerId;

    @Column(name = "stat_date", nullable = false)
    private LocalDate statDate;

    /** A {@link BannerSlot} name; empty for days counted before places were told apart whose place is not known. */
    @Column(name = "slot", nullable = false, length = 30)
    private String slot;

    protected BannerDailyStatId() {
    }

    public BannerDailyStatId(Long bannerId, LocalDate statDate, String slot) {
        this.bannerId = bannerId;
        this.statDate = statDate;
        this.slot = slot;
    }

    public Long getBannerId() { return bannerId; }
    public LocalDate getStatDate() { return statDate; }

    public String getSlot() {
        return slot;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof BannerDailyStatId that && Objects.equals(bannerId, that.bannerId)
                && Objects.equals(statDate, that.statDate) && Objects.equals(slot, that.slot);
    }

    @Override
    public int hashCode() {
        return Objects.hash(bannerId, statDate, slot);
    }
}
