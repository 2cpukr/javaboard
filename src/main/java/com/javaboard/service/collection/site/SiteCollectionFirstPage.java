package com.javaboard.service.collection.site;

import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * What the site's address opens (site settings {@value #KEY}, {@value #AUDIENCE_KEY}): the newest posts, or one of the
 * site's collections for visitors or for everyone. The newest posts too while that one is closed.
 */
@Component
public class SiteCollectionFirstPage implements SiteSettingDefinitions {

    public static final String KEY = "home.first_page";
    public static final String AUDIENCE_KEY = "home.first_page_for";
    public static final String LATEST = "latest";
    public static final String VISITORS = "visitors";
    public static final String EVERYONE = "everyone";

    private static final SiteSettingDefinition AUDIENCE = SiteSettingDefinition.choice(AUDIENCE_KEY, VISITORS,
            "첫 화면으로 고른 사이트 모음을 누구에게 보일지. 비회원만이면 로그인한 회원은 최신 글을 봅니다.",
            List.of(new SiteSettingDefinition.Choice(VISITORS, "비회원만"), new SiteSettingDefinition.Choice(EVERYONE, "모두")));

    private final SiteCollectionRepository collections;
    private final SiteCollections open;
    private final SiteSettingDefinition page;
    private final CachedSetting<String> picked;
    private final CachedSetting<String> audience;

    public SiteCollectionFirstPage(SettingCache settings, SiteCollectionRepository collections, SiteCollections open) {
        this.collections = collections;
        this.open = open;
        this.page = SiteSettingDefinition.choiceOf(KEY, LATEST,
                "사이트에 처음 들어왔을 때 보일 화면: 최신 글이나 사이트 모음 하나. 고른 모음이 닫히거나 글이 하나도 없으면 최신 글이 나옵니다.",
                this::choices, "최신 글이나 지금 있는 사이트 모음 중에서 고르세요.");
        this.picked = settings.text(page);
        this.audience = settings.text(AUDIENCE);
    }

    private List<SiteSettingDefinition.Choice> choices() {
        return Stream.concat(Stream.of(new SiteSettingDefinition.Choice(LATEST, "최신 글")),
                collections.findInOrder().stream().map(site ->
                        new SiteSettingDefinition.Choice(String.valueOf(site.getId()), site.getTitle()))).toList();
    }

    @Override
    public String settingGroup() {
        return SettingGroups.COLLECTION;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(page, AUDIENCE);
    }

    /** The open collection this viewer's first page is; empty for the newest posts. */
    public Optional<SiteCollection> of(boolean visitor) {
        if (LATEST.equals(picked.get()) || !visitor && !EVERYONE.equals(audience.get())) {
            return Optional.empty();
        }
        return open.open().stream().filter(this::isPicked).findFirst();
    }

    /** Whether the collection is the one chosen, whoever sees it. */
    public boolean isPicked(SiteCollection site) {
        return String.valueOf(site.getId()).equals(picked.get());
    }

    public boolean forEveryone() {
        return EVERYONE.equals(audience.get());
    }
}
