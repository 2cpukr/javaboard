package com.javaboard.service.search;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * How far site search counts its results on each board (site setting {@value #KEY}, 1000; 0: counts them all). A
 * common word matches a large part of the posts; counting stops one past the limit and the tab shows "1000+", so the
 * search does not read every match only to show a number.
 */
@Component
public class SearchCountLimit implements SiteSettingDefinitions {

    public static final String KEY = "search.count_limit";
    static final int DEFAULT = 1000;
    static final int MAX = 100_000;

    private final CachedSetting<Integer> limit;

    public SearchCountLimit(SiteSettingRepository settings,
                            @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.limit = new CachedSetting<>(settings, KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX, DEFAULT)), DEFAULT,
                settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, 0, MAX,
                "사이트 검색에서 게시판마다 결과를 몇 개까지 셀지 (넘으면 \"1000+\"처럼 표시, 0이면 모두 셈, 0~100000)",
                "검색 결과 수 상한은 0~100000 사이의 정수로 입력하세요."));
    }

    /** The limit; 0 for none. */
    public int get() {
        return limit.get();
    }
}
