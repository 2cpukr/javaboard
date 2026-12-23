package com.javaboard.service.searchlimit;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * How far a board search and the site search count their results on each board (site setting {@value #KEY}, 500; 0:
 * counts them all). A common word matches a large part of the posts; counting stops one past the limit and shows "500+",
 * so the search does not read every match only to show a number. The results after that are found when asked for
 * ({@link #enough}).
 */
@Component
public class SearchCountLimit implements SiteSettingDefinitions {

    public static final String KEY = "search.count_limit";
    static final int DEFAULT = 500;
    static final int MAX = 100_000;

    private final CachedSetting<Integer> limit;

    public SearchCountLimit(SettingCache settings) {
        this.limit = settings.of(KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX, DEFAULT)), DEFAULT);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, 0, MAX,
                "게시판 검색과 사이트 검색에서 게시판마다 결과를 몇 개까지 셀지 (넘으면 \"500+\"처럼 표시하고 마지막 쪽의 \"더 찾기\"로 이어 찾음, 0이면 모두 셈, 0~100000)",
                "검색 결과 수 상한은 0~100000 사이의 정수로 입력하세요."));
    }

    /** The limit; 0 for none. */
    public int get() {
        return limit.get();
    }

    /**
     * The limit to count to so page {@code page} can be shown, when the search has more than {@code limit} matches and
     * they fill only {@code pages} pages: "더 찾기" on the last page asks for the page after it, and the count goes on to
     * twice as many. The same limit when the page is there or counting stops.
     */
    public static int enough(int limit, boolean more, int page, int pages) {
        return more && page > pages && limit < MAX ? Math.min(limit * 2, MAX) : limit;
    }
}
