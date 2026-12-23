package com.javaboard.service.collection;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.collection.site.SiteCollectionFirstPage;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Whether members have a 내 글 모음 at all: site setting {@value #KEY} (group "모음", off at first). While off, the menu
 * and every collection's address are gone; what members chose stays. Templates use {@code @collectionSwitch}.
 */
@Component("collectionSwitch")
public class CollectionSwitch implements SiteSettingDefinitions {

    public static final String KEY = "member.collection_enabled";
    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(KEY, false,
            "내 글 모음 사용. 끄면 회원의 모음 메뉴와 모든 모음 주소가 닫힙니다. 회원이 고른 글과 꾸민 내용은 남아, "
                    + "다시 켜면 그대로 나옵니다. 글을 넣을 수 있는 게시판은 게시판 관리에서 켭니다.");

    private final CachedSetting<Boolean> enabled;

    public CollectionSwitch(SettingCache settings) {
        this.enabled = settings.flag(ENABLED);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.COLLECTION;
    }

    /** The members' collections, the site's, then the first page one of the site's may be. */
    @Override
    public List<String> startingOrder() {
        return List.of(KEY, SiteCollectionSwitch.KEY, SiteCollectionFirstPage.KEY, SiteCollectionFirstPage.AUDIENCE_KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(ENABLED);
    }

    public boolean enabled() {
        return enabled.get();
    }

    /** Refuses (404) while collections are off. */
    public void require() {
        if (!enabled()) {
            throw missing();
        }
    }

    public static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "글 모음을 찾을 수 없습니다.");
    }
}
