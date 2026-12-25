package com.javaboard.service.settings;

import com.javaboard.service.settings.sharepicture.SharePicture;
import com.javaboard.service.settings.siteicon.SiteIcon;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * The site's name and description. The name ({@link #title()}, setting "사이트 제목") is what every page shows as the
 * site: the browser tab title, the header logo's name and letter, the footer's copyright line. The description is every site page's {@code <meta name="description">} (search
 * engines show it under the link; a post's page uses its own text instead). It is kept in memory for
 * {@code javaboard.settings.cache-ttl} and dropped as soon as it is saved.
 */
@Component
public class GeneralSiteSettings implements SiteSettingDefinitions {

    public static final String TITLE_KEY = "site.title";
    public static final String DESCRIPTION_KEY = "site.description";
    static final String DEFAULT_DESCRIPTION = "Javaboard - The origin of web community";
    static final int MAX_DESCRIPTION = 300;

    static final String DEFAULT_TITLE = "Javaboard";

    private final CachedSetting<String> title;
    private final CachedSetting<String> description;

    public GeneralSiteSettings(SettingCache cache) {
        this.title = cache.of(TITLE_KEY,
                value -> Optional.of(value.strip()).filter(text -> !text.isEmpty()), DEFAULT_TITLE);
        this.description = cache.of(DESCRIPTION_KEY, value -> Optional.of(value.strip()), DEFAULT_DESCRIPTION);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    /** What a new site fills in first (icon, name, description, share picture) comes first. */
    @Override
    public List<String> startingOrder() {
        return List.of(SiteIcon.KEY, TITLE_KEY, DESCRIPTION_KEY, SharePicture.KEY, SiteLanguage.KEY, AdminListSettings.PAGE_SIZE_KEY,
                ServiceTimeZone.KEY, SiteTheme.KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.text(TITLE_KEY, DEFAULT_TITLE, "사이트 제목: 브라우저 탭 제목, 머리글 로고 옆 이름, 바닥글 저작권 줄, 메일에 쓰는 사이트 이름"),
                new SiteSettingDefinition(DESCRIPTION_KEY, "STRING", DEFAULT_DESCRIPTION,
                        "사이트 설명: 모든 화면의 검색엔진 설명(meta description), 글 화면은 글 내용 (" + MAX_DESCRIPTION
                                + "자까지, 비우면 넣지 않음)",
                        value -> Optional.ofNullable(value).map(String::strip).filter(text -> text.length() <= MAX_DESCRIPTION),
                        "사이트 설명은 " + MAX_DESCRIPTION + "자까지 쓸 수 있습니다."));
    }

    /** The site's name as pages show it; "Javaboard" while the setting is empty. */
    @Transactional(readOnly = true)
    public String title() {
        return title.get();
    }

    /** The first letter of the site's name, for the square logo mark of the shipped header. */
    @Transactional(readOnly = true)
    public String initial() {
        var name = title();
        return name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
    }

    /** The description for the page head, or an empty string when there is none. */
    @Transactional(readOnly = true)
    public String description() {
        return description.get();
    }
}
