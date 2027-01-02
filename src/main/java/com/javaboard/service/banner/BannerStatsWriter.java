package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerDailyStat;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerPlace;
import com.javaboard.repository.banner.BannerDailyStatRepository;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.repository.common.UpdateOrInsert;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Adds counts to a banner's day in one place in {@code banner_daily_stats} (update, else insert: {@link UpdateOrInsert}). */
@Component
class BannerStatsWriter {

    private final BannerDailyStatRepository stats;
    private final BannerRepository banners;
    private final UpdateOrInsert updateOrInsert;

    BannerStatsWriter(BannerDailyStatRepository stats, BannerRepository banners, UpdateOrInsert updateOrInsert) {
        this.stats = stats;
        this.banners = banners;
        this.updateOrInsert = updateOrInsert;
    }

    /** False when the counts could not be kept. */
    boolean add(BannerPlace place, LocalDate day, long impressions, long clicks) {
        return updateOrInsert.apply(() -> stats.addCounts(place.bannerId(), day, place.slot().name(), impressions, clicks),
                () -> new BannerDailyStat(place, day, group(place), impressions, clicks));
    }

    /** The one it shows with in that place, or the one it goes by when that changed meanwhile; {@code null} when it was deleted. */
    private BannerGroup group(BannerPlace place) {
        var now = Instant.now();
        return banners.findAllWithGroups(List.of(place.bannerId())).stream().findFirst().map(banner -> banner.getGroups().stream()
                .filter(group -> group.isShowingAt(now) && group.showsIn(place.slot())).findFirst().orElseGet(() -> banner.groupAt(now))).orElse(null);
    }
}
