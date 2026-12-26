package com.javaboard.service.searchlimit;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * How far a board search and the site search count their results on each board (site setting {@value #KEY}, 500; 0:
 * counts them all). A common word matches a large part of the posts; counting stops one past the limit and shows "500+",
 * so the search does not read every match only to show a number. The results after that are found when asked for
 * ({@link #enough}), up to {@value #MAX_KEY} (2,500): no page shows the ones after it, however it is asked for.
 */
@Component
public class SearchCountLimit implements SiteSettingDefinitions {

    public static final String KEY = "search.count_limit";
    public static final String MAX_KEY = "search.max_results";
    private static final int MAX = 100_000;
    private static final NumberSetting SETTING = new NumberSetting(KEY, 500, 0, MAX);
    private static final NumberSetting MAX_SETTING = new NumberSetting(MAX_KEY, 2_500, 100, MAX);

    private final CachedSetting<Integer> limit;
    private final CachedSetting<Integer> max;

    public SearchCountLimit(SettingCache settings) {
        this.limit = settings.number(SETTING);
        this.max = settings.number(MAX_SETTING);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING.definition(
                "게시판 검색과 사이트 검색에서 게시판마다 결과를 몇 개까지 셀지 (처음 한 번에 찾는 수. 넘으면 \"500+\"처럼 표시하고 마지막 쪽의 \"더 찾기\"로 이어 찾음, 0이면 모두 셈, 0~100000)",
                "검색 결과 수 상한은 0~100000 사이의 정수로 입력하세요."), MAX_SETTING.definition(
                "검색 한 번으로 볼 수 있는 결과의 최대 수 (\"더 찾기\"를 눌러도, 주소에 먼 쪽을 적어도 여기까지만 찾고 관리자에게 문의하라고 안내함, 100~100000)",
                "검색으로 볼 수 있는 최대 수는 100~100000 사이의 정수로 입력하세요."));
    }

    /** The limit; 0 for none. */
    public int get() {
        return limit.get();
    }

    /** How many of a search's results may be looked through. */
    public int max() {
        return max.get();
    }

    /** How many pages of {@code size} the {@code matching} results counted fill, as far as they may be looked through. */
    public static int pages(long matching, int size, int max) {
        return (int) ((Math.min(matching, max) + size - 1) / size);
    }

    /**
     * The limit to count to so page {@code page} can be shown, when the search has more than the {@code matching} results
     * counted up to {@code limit} and they fill only {@code pages} pages: "더 찾기" on the last page asks for the page after
     * it, and the count goes on to twice as many. The same limit when the page is there or {@code max} is reached.
     */
    public static int enough(int limit, boolean more, int page, int pages, long matching, int max) {
        return more && page > pages && matching < max ? (int) Math.min(limit * 2L, max) : limit;
    }

    /** {@code max} when the search has results after it, which no page shows; 0 when all can be seen. */
    public static int stoppedAt(long matching, boolean more, int max) {
        return matching > max || (more && matching == max) ? max : 0;
    }
}
