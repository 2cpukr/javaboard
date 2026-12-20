package com.javaboard.service.search;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.search.DailySearchStatRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The popular search keywords shown to everyone on the search page: the most searched keywords of the last
 * {@value #DAYS} days on the whole site (the board search statistics, every board), at most site setting {@value #KEY}
 * (0 by default: hidden until an administrator turns them on). Only keywords at least {@value #MIN_PEOPLE} people searched, so a rare keyword (a name, an
 * address) never shows; none with a word of the popular-hidden or search banned-word lists (admin 금지어). Read once
 * every {@code javaboard.search.popular-cache} (10 minutes) and when those settings change.
 */
@Component
public class PopularSearches implements SiteSettingDefinitions {

    public static final String KEY = "search.popular_size";
    static final int DEFAULT = 0;
    static final int MAX = 30;
    static final int DAYS = 7;
    static final int MIN_PEOPLE = 3;
    /** How many of the most searched keywords are read to fill the list after the hidden ones are left out. */
    private static final int READ_FACTOR = 5;
    private static final Set<String> WATCHED = Set.of(KEY, WordFilterList.POPULAR_HIDDEN.settingKey(),
            WordFilterList.SEARCH.settingKey(), WordFilterList.ALLOWED.settingKey());

    private final DailySearchStatRepository stats;
    private final WordFilter wordFilter;
    private final StorageTimeZone storageTimeZone;
    private final CachedSetting<Integer> size;
    private final RecentCache<String, List<String>> cache;

    public PopularSearches(DailySearchStatRepository stats, WordFilter wordFilter, StorageTimeZone storageTimeZone,
                           SiteSettingRepository settings,
                           @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl,
                           @Value("${javaboard.search.popular-cache:10m}") Duration cacheTtl) {
        this.stats = stats;
        this.wordFilter = wordFilter;
        this.storageTimeZone = storageTimeZone;
        this.size = new CachedSetting<>(settings, KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX, DEFAULT)), DEFAULT, settingsCacheTtl);
        this.cache = new RecentCache<>(1, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, 0, MAX,
                "검색 화면에 보일 인기 검색어 수 (기본 0 = 꺼짐, 관리자가 켜야 보임; 최근 " + DAYS + "일, " + MIN_PEOPLE + "명 이상 찾은 검색어, 0~" + MAX + ", 켤 때 10 권장)",
                "인기 검색어 수는 0~" + MAX + " 사이의 정수로 입력하세요."));
    }

    /** The keywords, most searched first; empty when turned off or nothing qualifies. */
    @Transactional(readOnly = true)
    public List<String> keywords() {
        int limit = size.get();
        if (limit == 0) {
            return List.of();
        }
        return cache.get("popular").orElseGet(() -> {
            var read = read(limit);
            cache.put("popular", read);
            return read;
        });
    }

    private List<String> read(int limit) {
        var today = LocalDate.now(storageTimeZone.zone());
        return stats.popular(today.minusDays(DAYS - 1), today, null, PageRequest.of(0, limit * READ_FACTOR)).stream()
                .filter(row -> ((Number) row[1]).longValue() >= MIN_PEOPLE)
                .map(row -> (String) row[0])
                .filter(wordFilter::shownAsPopular)
                .limit(limit)
                .toList();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (WATCHED.contains(event.key())) {
            size.evict();
            cache.removeIf(key -> true);
        }
    }
}
