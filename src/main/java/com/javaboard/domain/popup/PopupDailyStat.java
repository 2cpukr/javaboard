package com.javaboard.domain.popup;

import jakarta.persistence.*;

import java.time.LocalDate;

/** Impressions, link clicks and "다시 보지 않기" presses of one popup on one day of the storage time zone. */
@Entity
@Table(name = "popup_daily_stats")
public class PopupDailyStat {

    @EmbeddedId
    private PopupDailyStatId id;

    /** Only for the foreign key: counts that come after the popup was deleted are refused by the database. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "popup_id", insertable = false, updatable = false)
    private Popup popup;

    @Column(nullable = false)
    private Long impressions = 0L;

    @Column(nullable = false)
    private Long clicks = 0L;

    @Column(nullable = false)
    private Long hides = 0L;

    protected PopupDailyStat() {
    }

    public PopupDailyStat(Long popupId, LocalDate statDate, long impressions, long clicks, long hides) {
        this.id = new PopupDailyStatId(popupId, statDate);
        this.impressions = impressions;
        this.clicks = clicks;
        this.hides = hides;
    }

    public Long getPopupId() { return id.getPopupId(); }
    public LocalDate getStatDate() { return id.getStatDate(); }
    public long getImpressions() { return impressions; }
    public long getClicks() { return clicks; }
    public long getHides() { return hides; }
}
