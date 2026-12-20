package com.javaboard.service.analytics;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Google Analytics (GA4) on the public site pages ({@code AnalyticsPage}: home, board lists and posts, policies;
 * setting {@value #KEY}, empty: off), sent without the address's query. The page policy allows no inline
 * scripts, so Google's pasted snippet cannot run as it is: the administrator pastes the snippet or just its
 * measurement ID ({@code G-…}), only the ID is kept, and the site head loads Google's {@code gtag.js} with it plus
 * this site's {@code site-ui/analytics.js}, which does what the snippet's inline part did. Pages showing it allow
 * Google's analytics hosts ({@code PageContentSecurityPolicy.allowAnalytics}); admin pages never load it.
 */
@Component
public class SiteAnalytics implements SiteSettingDefinitions {

    public static final String KEY = "analytics.script";
    public static final String PUBLIC_TITLES_KEY = "analytics.public_titles";
    public static final String MEMBER_TITLES_KEY = "analytics.member_titles";

    /** Whose post a post page shows, for {@link #sendsTitle}. */
    public enum PostKind {
        /** On a board visitors may read. */
        PUBLIC,
        /** On a board visitors may not read. */
        MEMBERS_ONLY,
        /** A secret post: its title never goes. */
        SECRET
    }
    private static final Pattern MEASUREMENT_ID = Pattern.compile("\\bG-[A-Z0-9]{4,20}\\b");
    private static final String SCRIPT = "https://www.googletagmanager.com/gtag/js?id=";

    private final CachedSetting<String> id;
    private final CachedSetting<Boolean> publicTitles;
    private final CachedSetting<Boolean> memberTitles;

    public SiteAnalytics(SiteSettingRepository repository,
                         @Value("${javaboard.board.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.id = new CachedSetting<>(repository, KEY, SiteAnalytics::measurementId, "", cacheTtl);
        this.publicTitles = new CachedSetting<>(repository, PUBLIC_TITLES_KEY,
                value -> Optional.of(Boolean.parseBoolean(value)), true, cacheTtl);
        this.memberTitles = new CachedSetting<>(repository, MEMBER_TITLES_KEY,
                value -> Optional.of(Boolean.parseBoolean(value)), false, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", "",
                "구글 애널리틱스(GA4): 구글이 준 코드를 그대로 붙이거나 측정 ID(G-로 시작)만 입력 (측정 ID만 저장, 첫 화면·게시판·약관 같은 공개 화면에만 들어감, 비우면 끔)",
                SiteAnalytics::measurementId,
                "구글 애널리틱스 측정 ID(G-로 시작)를 찾을 수 없습니다. 코드를 그대로 붙이거나 측정 ID만 입력하세요."),
                SiteSettingDefinition.bool(PUBLIC_TITLES_KEY, true,
                        "구글 애널리틱스에 공개 게시판(비회원도 읽음) 글의 제목을 보냄. 끄면 글 제목 대신 게시판 이름"),
                SiteSettingDefinition.bool(MEMBER_TITLES_KEY, false,
                        "구글 애널리틱스에 회원 전용 게시판(비회원은 못 읽음) 글의 제목을 보냄. 끄면 글 제목 대신 게시판 이름(비밀글 제목은 늘 안 보냄)"));
    }

    /** The measurement ID in a pasted value ({@code ""} for an empty one); empty when there is text but no ID. */
    static Optional<String> measurementId(String value) {
        if (value == null || value.isBlank()) {
            return Optional.of("");
        }
        var matcher = MEASUREMENT_ID.matcher(value);
        return matcher.find() ? Optional.of(matcher.group()) : Optional.empty();
    }

    /** The measurement ID, or an empty string when analytics is off. */
    @Transactional(readOnly = true)
    public String id() {
        return id.get();
    }

    /** Whether a post page of this kind sends the post's title to analytics (otherwise the board's name). */
    @Transactional(readOnly = true)
    public boolean sendsTitle(PostKind kind) {
        return switch (kind) {
            case PUBLIC -> publicTitles.get();
            case MEMBERS_ONLY -> memberTitles.get();
            case SECRET -> false;
        };
    }

    /** Google's script for a measurement ID. */
    public static String scriptUrl(String measurementId) {
        return SCRIPT + measurementId;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            id.evict();
        } else if (PUBLIC_TITLES_KEY.equals(event.key())) {
            publicTitles.evict();
        } else if (MEMBER_TITLES_KEY.equals(event.key())) {
            memberTitles.evict();
        }
    }
}
