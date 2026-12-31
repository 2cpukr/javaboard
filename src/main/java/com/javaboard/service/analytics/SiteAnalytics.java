package com.javaboard.service.analytics;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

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
    /** The member app's own switch, apart from the web pages' measurement ID: the app has its own (Firebase) values. */
    public static final String APP_KEY = "analytics.app_enabled";
    /** Which property's numbers the admin screen reads (service/analytics/google); apart from the measurement ID, which only sends. */
    public static final String PROPERTY_KEY = "analytics.property_id";
    private static final SiteSettingDefinition APP = SiteSettingDefinition.bool(APP_KEY, false,
            "앱에서 구글 애널리틱스를 씀(Firebase 값을 넣어 만든 앱만). 첫 화면·게시판 목록·글 보기만 보내고 비밀글·마이페이지·쪽지 등은 안 보냄. 글 제목은 analytics.public_titles와 analytics.member_titles를 따름. 끄면 앱은 아무것도 안 보냄(켜져 있던 앱은 다시 켤 때부터)");
    private static final SiteSettingDefinition PUBLIC_TITLES = SiteSettingDefinition.bool(PUBLIC_TITLES_KEY, true,
            "구글 애널리틱스에 공개 게시판(비회원도 읽음) 글의 제목을 보냄. 끄면 글 제목 대신 게시판 이름");
    private static final SiteSettingDefinition MEMBER_TITLES = SiteSettingDefinition.bool(MEMBER_TITLES_KEY, false,
            "구글 애널리틱스에 회원 전용 게시판(비회원은 못 읽음) 글의 제목을 보냄. 끄면 글 제목 대신 게시판 이름(비밀글 제목은 늘 안 보냄)");

    /** Whose post a post page shows, for {@link #sendsTitle}. */
    public enum PostKind {
        /** On a board visitors may read. */
        PUBLIC,
        /** On a board visitors may not read. */
        MEMBERS_ONLY,
        /** A secret post: its title never goes. */
        SECRET
    }
    private static final Pattern PROPERTY_ID = Pattern.compile("(?:properties/)?([0-9]{4,15})");
    private static final String PROPERTY_REFUSED =
            "속성 ID는 숫자로만 된 값입니다. G-로 시작하는 측정 ID가 아니라 구글 애널리틱스의 관리 → 속성 세부정보에 있는 숫자를 넣으세요.";
    private static final Pattern MEASUREMENT_ID = Pattern.compile("\\bG-[A-Z0-9]{4,20}\\b");
    private static final String SCRIPT = "https://www.googletagmanager.com/gtag/js?id=";

    private final CachedSetting<String> id;
    private final CachedSetting<String> property;
    private final CachedSetting<Boolean> publicTitles;
    private final CachedSetting<Boolean> memberTitles;
    private final CachedSetting<Boolean> app;

    public SiteAnalytics(SettingCache cache) {
        this.id = cache.of(KEY, SiteAnalytics::measurementId, "");
        this.property = cache.of(PROPERTY_KEY, SiteAnalytics::propertyId, "");
        this.publicTitles = cache.flag(PUBLIC_TITLES);
        this.memberTitles = cache.flag(MEMBER_TITLES);
        this.app = cache.flag(APP);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.ANALYTICS;
    }

    @Override
    public List<String> startingOrder() {
        return List.of(KEY, PROPERTY_KEY, APP_KEY, MEMBER_TITLES_KEY, PUBLIC_TITLES_KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", "",
                "구글 애널리틱스(GA4): 구글이 준 코드를 그대로 붙이거나 측정 ID(G-로 시작)만 입력 (측정 ID만 저장, 첫 화면·게시판·약관 같은 공개 화면에만 들어감, 비우면 끔)",
                SiteAnalytics::measurementId,
                "구글 애널리틱스 측정 ID(G-로 시작)를 찾을 수 없습니다. 코드를 그대로 붙이거나 측정 ID만 입력하세요."),
                new SiteSettingDefinition(PROPERTY_KEY, "STRING", "",
                        "구글 애널리틱스 속성 ID(숫자): 관리자 통계 → 구글 애널리틱스 화면이 이 속성의 숫자를 구글에서 읽어 옴. 서버에 열쇠 파일(JAVABOARD_GA_CREDENTIALS_FILE)이 있어야 하고, 비우면 끔",
                        SiteAnalytics::propertyId, PROPERTY_REFUSED),
                APP,
                PUBLIC_TITLES,
                MEMBER_TITLES);
    }

    /** The measurement ID in a pasted value ({@code ""} for an empty one); empty when there is text but no ID. */
    static Optional<String> measurementId(String value) {
        if (value == null || value.isBlank()) {
            return Optional.of("");
        }
        var matcher = MEASUREMENT_ID.matcher(value);
        return matcher.find() ? Optional.of(matcher.group()) : Optional.empty();
    }

    /** A property ID as it is stored ({@code ""} for an empty one); empty when the text is none. */
    static Optional<String> propertyId(String value) {
        if (value == null || value.isBlank()) {
            return Optional.of("");
        }
        var matcher = PROPERTY_ID.matcher(value.strip());
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    /** The property ID typed by an administrator, or the refusal that says where the right one is. */
    public static String requirePropertyId(String value) {
        return propertyId(value).filter(id -> !id.isEmpty())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "propertyId", PROPERTY_REFUSED));
    }

    /** The property whose numbers the admin screen shows, or an empty string. */
    @Transactional(readOnly = true)
    public String property() {
        return property.get();
    }

    /** The measurement ID, or an empty string when analytics is off. */
    @Transactional(readOnly = true)
    public String id() {
        return id.get();
    }

    /** Whether the member app sends its screens to analytics. */
    @Transactional(readOnly = true)
    public boolean app() {
        return app.get();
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
}
