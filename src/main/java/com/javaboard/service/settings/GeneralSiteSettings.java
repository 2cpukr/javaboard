package com.javaboard.service.settings;

import com.javaboard.repository.settings.SiteSettingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The site's name and description. The name ({@link #title()}, setting "사이트 제목") is what every page shows as the
 * site: the browser tab title, the header logo's name and letter, the footer's copyright line. The description is every site page's {@code <meta name="description">} (search
 * engines show it under the link; a post's page uses its own text instead). It is kept in memory for
 * {@code javaboard.board.settings-cache-ttl} and dropped as soon as it is saved.
 */
@Component
public class GeneralSiteSettings implements SiteSettingDefinitions {

    public static final String TITLE_KEY = "site.title";
    public static final String DESCRIPTION_KEY = "site.description";
    static final int MAX_DESCRIPTION = 300;

    static final String DEFAULT_TITLE = "Javaboard";

    private final CachedSetting<String> title;
    private final CachedSetting<String> description;

    public GeneralSiteSettings(SiteSettingRepository repository,
                               @Value("${javaboard.board.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.title = new CachedSetting<>(repository, TITLE_KEY,
                value -> Optional.of(value.strip()).filter(text -> !text.isEmpty()), DEFAULT_TITLE, cacheTtl);
        this.description = new CachedSetting<>(repository, DESCRIPTION_KEY, value -> Optional.of(value.strip()), "",
                cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.text(TITLE_KEY, DEFAULT_TITLE, "사이트 제목: 브라우저 탭 제목, 머리글 로고 옆 이름, 바닥글 저작권 줄, 메일에 쓰는 사이트 이름"),
                new SiteSettingDefinition(DESCRIPTION_KEY, "STRING", "커뮤니티 게시판",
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

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (DESCRIPTION_KEY.equals(event.key())) {
            description.evict();
        }
        if (TITLE_KEY.equals(event.key())) {
            title.evict();
        }
    }
}
