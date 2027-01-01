package com.javaboard.service.linksummary;

import com.javaboard.service.board.home.HomeLinks;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Where "오늘의 링크" shows (user decision 2027-01-01: its own page, the home page and the sidebar): the page and the sidebar's box on or
 * off, the home page's where the administrator places it ({@code links} in home.rows, {@link HomeLinks}).
 * All of them need the AI summaries of links ({@link LinkSummarySettings#enabled}).
 */
@Component
public class TodayLinkSettings implements SiteSettingDefinitions, HomeLinks {

    public static final String PAGE_KEY = "today_links.page_enabled";
    public static final String SIDEBAR_KEY = "today_links.sidebar_enabled";
    private static final SiteSettingDefinition PAGE = SiteSettingDefinition.bool(PAGE_KEY, true,
            "오늘의 링크 화면 (회원들이 글에 올린 링크와 AI 요약을 날짜별로 모은 화면 /links. 휴대폰은 위쪽 게시판 줄의 \"링크\". 링크 AI 요약을 켰을 때만)");
    private static final SiteSettingDefinition SIDEBAR = SiteSettingDefinition.bool(SIDEBAR_KEY, true,
            "오른쪽 메뉴 아래의 오늘의 링크 상자 (요약 없이 출처와 제목만 세 개, PC만. 첫 화면에 상자가 보일 때 그 화면에서는 숨음)");

    private final LinkSummarySettings summaries;
    private final CachedSetting<Boolean> page;
    private final CachedSetting<Boolean> sidebar;

    public TodayLinkSettings(SettingCache settings, LinkSummarySettings summaries) {
        this.summaries = summaries;
        this.page = settings.flag(PAGE);
        this.sidebar = settings.flag(SIDEBAR);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.AI;
    }

    @Override
    public String settingsPage() {
        return LinkSummarySettings.PAGE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(PAGE, SIDEBAR);
    }

    /** The page is there. */
    public boolean page() {
        return summaries.enabled() && page.get();
    }

    @Override
    public boolean kept() {
        return summaries.enabled();
    }

    public boolean sidebar() {
        return summaries.enabled() && sidebar.get();
    }

    /** As the administrator left them, whether or not links are summarised: page, sidebar. */
    List<Boolean> chosen() {
        return List.of(page.get(), sidebar.get());
    }
}
