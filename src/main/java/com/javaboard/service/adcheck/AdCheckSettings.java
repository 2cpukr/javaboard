package com.javaboard.service.adcheck;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * How many posts a day an AI is asked about at most ({@value #LIMIT_KEY}). Which boards are looked at is each board's
 * own setting (게시판 관리 "AI로 광고 글 찾기", off by default, user decision 2026-12-30).
 */
@Component
public class AdCheckSettings implements SiteSettingDefinitions {

    public static final String LIMIT_KEY = "ad_check.daily_limit";
    /** The admin screen where this is changed. */
    static final String PAGE = "/admin/ad-check";
    private static final NumberSetting LIMIT = new NumberSetting(LIMIT_KEY, 500, 1, 100_000);

    private final CachedSetting<Integer> limit;

    public AdCheckSettings(SettingCache settings) {
        this.limit = settings.number(LIMIT);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.AI;
    }

    @Override
    public String settingsPage() {
        return PAGE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(LIMIT.definition("AI로 광고 글 찾기 하루 한도(개) (1~100000, 기본 500, 넘으면 그날 올린 글은 보지 않음. "
                + "볼 게시판은 게시판 관리에서 켬)", "광고 글 찾기 하루 한도는 1~100000 사이의 정수로 입력하세요."));
    }

    int dailyLimit() {
        return limit.get();
    }
}
