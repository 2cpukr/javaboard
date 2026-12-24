package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerDailyStat;
import com.javaboard.repository.banner.BannerDailyStatRepository;
import com.javaboard.repository.common.UpdateOrInsert;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Adds counts to a banner's day in {@code banner_daily_stats} (update, else insert: {@link UpdateOrInsert}). */
@Component
class BannerStatsWriter {

    private final BannerDailyStatRepository stats;
    private final UpdateOrInsert updateOrInsert;

    BannerStatsWriter(BannerDailyStatRepository stats, UpdateOrInsert updateOrInsert) {
        this.stats = stats;
        this.updateOrInsert = updateOrInsert;
    }

    /** False when the counts could not be kept. */
    boolean add(Long bannerId, LocalDate day, long impressions, long clicks) {
        return updateOrInsert.apply(() -> stats.addCounts(bannerId, day, impressions, clicks),
                () -> new BannerDailyStat(bannerId, day, impressions, clicks));
    }
}
