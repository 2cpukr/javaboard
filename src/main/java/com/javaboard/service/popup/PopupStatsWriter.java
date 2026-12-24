package com.javaboard.service.popup;

import com.javaboard.domain.popup.PopupDailyStat;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.popup.PopupDailyStatRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Adds counts to a popup's day in {@code popup_daily_stats} (update, else insert: {@link UpdateOrInsert}). */
@Component
class PopupStatsWriter {

    private final PopupDailyStatRepository stats;
    private final UpdateOrInsert updateOrInsert;

    PopupStatsWriter(PopupDailyStatRepository stats, UpdateOrInsert updateOrInsert) {
        this.stats = stats;
        this.updateOrInsert = updateOrInsert;
    }

    /** False when the counts could not be kept. */
    boolean add(Long popupId, LocalDate day, long impressions, long clicks, long hides) {
        return updateOrInsert.apply(() -> stats.addCounts(popupId, day, impressions, clicks, hides),
                () -> new PopupDailyStat(popupId, day, impressions, clicks, hides));
    }
}
