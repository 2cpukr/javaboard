package com.javaboard.service.collection;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Whether the site has 모음 at all: site setting {@value #KEY} (group "모음", off at first). While off, its
 * address is gone; what was picked stays, and managers may prepare it.
 */
@Component("siteCollectionSwitch")
public class SiteCollectionSwitch implements SiteSettingDefinitions {

    public static final String KEY = "site.collection_enabled";
    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(KEY, false,
            "모음 사용. 끄면 모음 주소가 닫힙니다. 고른 글은 남습니다. "
                    + "모음(/moum/)을 고를 사람은 관리자 메뉴 \"모음\"에서 정하고, 글을 넣을 수 있는 게시판은 게시판 관리의 \"내 글 모음에 넣기\"로 켭니다.");

    private final CachedSetting<Boolean> enabled;

    public SiteCollectionSwitch(SettingCache settings) {
        this.enabled = settings.flag(ENABLED);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.COLLECTION;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(ENABLED);
    }

    public boolean enabled() {
        return enabled.get();
    }
}
