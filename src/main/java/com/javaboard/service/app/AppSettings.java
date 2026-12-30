package com.javaboard.service.app;

import com.javaboard.service.visitor.AppPlatform;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.service.attendance.AttendanceSettings;
import com.javaboard.service.message.BlockLimits;
import com.javaboard.service.point.gift.PointGiftSettings;
import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.dto.app.AppInfoView;
import com.javaboard.dto.app.AppSocialProviderView;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.security.PasswordRevealSetting;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.minigame.MiniGames;
import com.javaboard.service.policy.PolicyDocuments;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The member app's settings ({@code app.*}), one group "앱" on the settings screen: how long a sign-in lasts, the
 * oldest version that may still connect (each {@link AppPlatform} its own), a maintenance notice and the store links.
 * Read through a short cache ({@code javaboard.settings.cache-ttl}); a saved value applies at once on the server that
 * saved it.
 */
@Component
public class AppSettings implements SiteSettingDefinitions {

    public static final String ACCESS_MINUTES_KEY = "app.access_token_minutes";
    public static final String KEEP_DAYS_KEY = "app.login_keep_days";
    public static final String MAINTENANCE_KEY = "app.maintenance";
    public static final String MAINTENANCE_MESSAGE_KEY = "app.maintenance_message";
    public static final String ANDROID_STORE_KEY = "app.android_store_url";
    public static final String IOS_STORE_KEY = "app.ios_store_url";
    public static final String SIGN_IN_CALLBACK_KEY = "app.sign_in_callback";
    public static final String ANDROID_PACKAGE_KEY = "app.android_package";
    private static final Set<String> SIGN_IN_SETTINGS =
            Set.of(ACCESS_MINUTES_KEY, KEEP_DAYS_KEY, SIGN_IN_CALLBACK_KEY, ANDROID_PACKAGE_KEY);

    /** Where the app's browser goes when an SNS sign-in ends: the app's own address scheme. */
    static final String DEFAULT_SIGN_IN_CALLBACK = "javaboard://auth";
    private static final Pattern CALLBACK = Pattern.compile("[a-z][a-z0-9+.-]*://[^\\s?#]+");
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z]\\w*(\\.[A-Za-z]\\w*)+");
    /** Plain http would carry the code in the clear; the others are not app addresses. */
    private static final Set<String> UNSAFE_SCHEMES = Set.of("http", "javascript", "data", "file", "vbscript", "blob");

    /** A post's web address after the site address, for sharing (Open Graph preview). */
    static final String SHARE_PATH = "/boards/{code}/{id}";

    static final String DEFAULT_MAINTENANCE_MESSAGE = "서비스 점검 중입니다. 잠시 후 다시 이용해 주세요.";

    private static final NumberSetting KEEP_DAYS = new NumberSetting(KEEP_DAYS_KEY, 30, 1, 365);
    private static final NumberSetting ACCESS_MINUTES = new NumberSetting(ACCESS_MINUTES_KEY, 30, 5, 1440);
    private static final SiteSettingDefinition MAINTENANCE = SiteSettingDefinition.bool(MAINTENANCE_KEY, false,
            "앱 점검 중: 켜면 앱에 점검 안내를 보여 주고 다른 기능은 쓰지 못합니다");
    private static final SiteSettingDefinition MAINTENANCE_MESSAGE =
            SiteSettingDefinition.text(MAINTENANCE_MESSAGE_KEY, DEFAULT_MAINTENANCE_MESSAGE, "앱 점검 안내문");

    /** What the app reads at start and when a request is refused. */
    public record Current(Duration accessTokenLifetime, Duration loginKeep, Map<AppPlatform, Versions> versions,
                          boolean maintenance, String maintenanceMessage,
                          String androidStoreUrl, String iosStoreUrl, String signInCallback,
                          String androidPackage) {

        /** The versions set for {@code platform}; none when the app did not say a platform we know. */
        public Versions versionsFor(Optional<AppPlatform> platform) {
            return platform.map(versions::get).orElse(Versions.NONE);
        }
    }

    /** One platform's oldest version that may still connect and its newest one, each only when set. */
    public record Versions(Optional<AppVersion> min, Optional<AppVersion> latest) {
        static final Versions NONE = new Versions(Optional.empty(), Optional.empty());
    }

    private record CachedVersions(CachedSetting<Optional<AppVersion>> min, CachedSetting<Optional<AppVersion>> latest) {
        Versions get() {
            return new Versions(min.get(), latest.get());
        }
    }

    private final CachedSetting<Integer> keepDays;
    private final CachedSetting<Integer> accessMinutes;
    private final CachedSetting<Boolean> maintenance;
    private final CachedSetting<String> maintenanceMessage;
    private final Map<AppPlatform, CachedVersions> versions = new EnumMap<>(AppPlatform.class);
    private final CachedSetting<String> androidStore;
    private final CachedSetting<String> iosStore;
    private final CachedSetting<String> signInCallback;
    private final CachedSetting<String> androidPackage;
    private final PasswordRevealSetting passwordReveal;
    private final MailSettings mail;
    private final MiniGames miniGames;
    private final AttendanceSettings attendance;
    private final PointGiftSettings pointGift;
    private final BlockLimits blocks;
    private final SiteAnalytics analytics;
    private final SiteRestrictions restrictions;

    public AppSettings(SettingCache cache, MailSettings mail, PasswordRevealSetting passwordReveal,
                       MiniGames miniGames, AttendanceSettings attendance, PointGiftSettings pointGift,
                       BlockLimits blocks, SiteAnalytics analytics, SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.analytics = analytics;
        this.mail = mail;
        this.passwordReveal = passwordReveal;
        this.miniGames = miniGames;
        this.attendance = attendance;
        this.pointGift = pointGift;
        this.blocks = blocks;
        this.keepDays = cache.number(KEEP_DAYS);
        this.accessMinutes = cache.number(ACCESS_MINUTES);
        this.maintenance = cache.flag(MAINTENANCE);
        this.maintenanceMessage = cache.text(MAINTENANCE_MESSAGE);
        for (var platform : AppPlatform.values()) {
            versions.put(platform, new CachedVersions(versionCache(cache, minVersionKey(platform)),
                    versionCache(cache, latestVersionKey(platform))));
        }
        this.androidStore = cache.of(ANDROID_STORE_KEY, value -> Optional.of(value.strip()), "");
        this.iosStore = cache.of(IOS_STORE_KEY, value -> Optional.of(value.strip()), "");
        this.signInCallback = cache.of(SIGN_IN_CALLBACK_KEY,
                value -> normalizeCallback(value).filter(callback -> !callback.isEmpty()), DEFAULT_SIGN_IN_CALLBACK);
        this.androidPackage = cache.of(ANDROID_PACKAGE_KEY, AppSettings::normalizePackage, "");
    }

    public static String minVersionKey(AppPlatform platform) {
        return "app." + platform.id() + "_min_version";
    }

    public static String latestVersionKey(AppPlatform platform) {
        return "app." + platform.id() + "_latest_version";
    }

    private static CachedSetting<Optional<AppVersion>> versionCache(SettingCache cache, String key) {
        return cache.of(key, value -> Optional.of(AppVersion.parse(value)), Optional.empty());
    }

    @Override
    public String settingGroup() {
        return SettingGroups.APP;
    }

    /** How long an app sign-in lasts, and where it ends: whoever receives the code there signs in as the member. */
    @Override
    public boolean superAdminOnly(String key) {
        return SIGN_IN_SETTINGS.contains(key);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var settings = new ArrayList<>(List.of(
                KEEP_DAYS.definition(
                        "앱 로그인 유지 기간(일, 1~365): 이 기간 동안 앱을 쓰지 않으면 다시 로그인합니다. 앱을 쓸 때마다 다시 이 기간만큼 늘어납니다. 회원이 연결한 AI 앱(MCP)도 같습니다",
                        "앱 로그인 유지 기간은 1~365 사이의 정수여야 합니다."),
                ACCESS_MINUTES.definition(
                        "앱 접근 토큰 유효 시간(분, 5~1440): 지나면 앱이 로그인 유지 토큰으로 자동으로 새로 받습니다. 회원이 연결한 AI 앱(MCP)도 같습니다",
                        "앱 접근 토큰 유효 시간은 5~1440 사이의 정수여야 합니다."),
                MAINTENANCE,
                MAINTENANCE_MESSAGE,
                SiteSettingDefinition.text(ANDROID_STORE_KEY, "", "안드로이드 앱 업데이트 주소(Play 스토어)"),
                SiteSettingDefinition.text(IOS_STORE_KEY, "", "iOS 앱 업데이트 주소(App Store)"),
                new SiteSettingDefinition(SIGN_IN_CALLBACK_KEY, "STRING", DEFAULT_SIGN_IN_CALLBACK,
                        "앱 SNS 로그인 돌아갈 주소(예: javaboard://auth): SNS 로그인을 마친 브라우저가 이 주소로 앱을 엽니다. 앱에 등록한 주소와 같아야 합니다(최고 관리자만 바꿈)",
                        AppSettings::normalizeCallback, "돌아갈 주소는 javaboard://auth처럼 앱 주소(또는 https 주소) 형식이어야 하고 ?와 #는 쓸 수 없습니다."),
                new SiteSettingDefinition(ANDROID_PACKAGE_KEY, "STRING", "",
                        "안드로이드 앱 패키지 이름(예: kr.example.app): 적으면 안드로이드에서 SNS 로그인을 마친 브라우저가 이 앱만 엽니다. 같은 주소를 쓰는 다른 앱은 로그인 정보를 받지 못합니다. 스토어에 낸 앱의 이름과 같아야 하고, 비우면 주소가 맞는 앱을 엽니다(최고 관리자만 바꿈)",
                        AppSettings::normalizePackage, "패키지 이름은 kr.example.app처럼 영문·숫자·밑줄을 점으로 이은 형식이어야 합니다.")));
        for (var platform : AppPlatform.values()) {
            settings.add(version(minVersionKey(platform), platform.label()
                    + " 앱 최소 버전(예: 1.2.0): 이보다 낮은 버전은 업데이트해야 쓸 수 있습니다. 비우면 제한 없음"));
            settings.add(version(latestVersionKey(platform), platform.label()
                    + " 앱 최신 버전(예: 1.3.0): 이보다 낮으면 앱이 업데이트를 권합니다. 비우면 안내 없음"));
        }
        return settings;
    }

    private static SiteSettingDefinition version(String key, String description) {
        return new SiteSettingDefinition(key, "STRING", "", description, AppVersion::normalizeSetting,
                "버전은 1.2.0처럼 숫자와 점으로 입력하거나 비워 두세요.");
    }

    @Transactional(readOnly = true)
    public Current current() {
        var current = new EnumMap<AppPlatform, Versions>(AppPlatform.class);
        versions.forEach((platform, cached) -> current.put(platform, cached.get()));
        return new Current(Duration.ofMinutes(accessMinutes.get()), Duration.ofDays(keepDays.get()),
                current, maintenance.get(), maintenanceMessage.get(),
                androidStore.get(), iosStore.get(), signInCallback.get(), androidPackage.get());
    }

    /**
     * What the app reads at start; {@code appVersion} and {@code appPlatform} are the version and platform it says
     * it is (may be missing), the SNS list and whether account recovery works and the text length limits come from their own modules.
     */
    @Transactional(readOnly = true)
    public AppInfoView info(String appVersion, String appPlatform, List<AppSocialProviderView> socialProviders,
                            boolean accountRecovery, AppTextLimits.Limits textLimits) {
        var current = current();
        var version = AppVersion.parse(appVersion);
        var versions = current.versionsFor(AppPlatform.parse(appPlatform));
        return new AppInfoView(versions.min().map(AppVersion::toString).orElse(null),
                versions.latest().map(AppVersion::toString).orElse(null),
                AppVersion.olderThan(version, versions.min()), AppVersion.olderThan(version, versions.latest()),
                current.maintenance(), current.maintenance() ? current.maintenanceMessage() : null,
                current.androidStoreUrl(), current.iosStoreUrl(),
                PolicyDocuments.page(PolicyDocuments.TERMS), PolicyDocuments.page(PolicyDocuments.PRIVACY),
                List.copyOf(socialProviders), current.signInCallback(), accountRecovery, textLimits.content(),
                textLimits.comment(), textLimits.message(), textLimits.searchWord(),
                mail.siteUrl().isBlank() ? null : mail.siteUrl(), SHARE_PATH, passwordReveal.enabled(), textLimits.nickname(),
                !miniGames.enabledInApp().isEmpty(), attendance.enabled(), pointGift.open(), blocks.enabled(), analytics.app(),
                restrictions.readOnly(), restrictions.readOnly() && !restrictions.reason().isEmpty() ? restrictions.reason() : null);
    }

    /** An Android application id, or blank for none. */
    static Optional<String> normalizePackage(String value) {
        var stripped = value == null ? "" : value.strip();
        return stripped.isEmpty() || PACKAGE.matcher(stripped).matches() ? Optional.of(stripped) : Optional.empty();
    }

    /** An app address ({@code scheme://path}, no query or fragment); blank means the default. */
    static Optional<String> normalizeCallback(String value) {
        if (value == null || value.isBlank()) {
            return Optional.of("");
        }
        var stripped = value.strip();
        var scheme = stripped.substring(0, Math.max(stripped.indexOf(':'), 0));
        return CALLBACK.matcher(stripped).matches() && !UNSAFE_SCHEMES.contains(scheme)
                ? Optional.of(stripped) : Optional.empty();
    }
}
