package com.javaboard.domain.banner;

import jakarta.persistence.*;
import java.time.LocalDate;

/**
 * Impressions and clicks of one banner on one day of the storage time zone ({@code banner_daily_stats}), with the group
 * the banner was in when the day's first ones were written: a banner moved later leaves them with that group.
 */
@Entity
@Table(name = "banner_daily_stats")
public class BannerDailyStat {

    @EmbeddedId
    private BannerDailyStatId id;

    @Column(nullable = false)
    private Long impressions = 0L;

    @Column(nullable = false)
    private Long clicks = 0L;

    /** {@code null} when the banner was deleted before its counts were written. */
    @Column(name = "banner_group_id")
    private Long groupId;

    /** Kept with the counts for when the group is deleted; follows its renames. */
    @Column(name = "group_name", length = 100)
    private String groupName;

    protected BannerDailyStat() {
    }

    public BannerDailyStat(Long bannerId, LocalDate statDate, BannerGroup group, long impressions, long clicks) {
        this.id = new BannerDailyStatId(bannerId, statDate);
        this.groupId = group == null ? null : group.getId();
        this.groupName = group == null ? null : group.getName();
        this.impressions = impressions;
        this.clicks = clicks;
    }

    public Long getBannerId() { return id.getBannerId(); }
    public LocalDate getStatDate() { return id.getStatDate(); }
    public String getGroupName() { return groupName; }
    public long getImpressions() { return impressions; }
    public long getClicks() { return clicks; }
}
